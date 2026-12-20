package pl.webglobe.sejf

import java.security.GeneralSecurityException
import javax.crypto.spec.SecretKeySpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.SecretKeyFactory
import android.content.Context
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class UnlockCancelled : Exception()

class VaultKeyLost : Exception()

class WrongSecret : Exception()

enum class SecretKind { PIN, PASSWORD }

data class SecretBox(val kind: SecretKind, val iterations: Int, val salt: ByteArray, val box: ByteArray) {
    fun clear() = box.fill(0)
}

sealed interface UnlockResult {
    class Opened(val vault: Vault, val secret: SecretBox?) : UnlockResult
    class NeedsSecret(val secret: SecretBox) : UnlockResult
}

object Storage {
    private const val ALIAS = "vault-v1"

    fun folder(context: Context): File = File(context.noBackupFilesDir, "S1")

    private fun keyFile(context: Context): File = File(context.noBackupFilesDir, "$ALIAS.key")

    fun exports(context: Context): File = File(context.cacheDir, "SejfExports")

    fun reset(context: Context) {
        folder(context).deleteRecursively()
        keyFile(context).delete()
        runCatching { keyStore().deleteEntry(ALIAS) }
        Vault.syncFolder(context.noBackupFilesDir)
    }

    fun erase(context: Context) {
        reset(context)
        runCatching { keyStore().let { store -> store.aliases().toList().forEach { store.deleteEntry(it) } } }
        listOf(context.noBackupFilesDir, context.filesDir, context.cacheDir, context.codeCacheDir).forEach { dir ->
            dir.listFiles()?.forEach { it.deleteRecursively() }
        }
        File(context.applicationInfo.dataDir, "shared_prefs").listFiles()?.forEach { file ->
            context.deleteSharedPreferences(file.nameWithoutExtension)
        }
    }

    private fun keyStore(): KeyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    private fun createWrappingKey(): SecretKey {
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setUserAuthenticationRequired(true)
                .setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL)
                .setInvalidatedByBiometricEnrollment(false)
                .build(),
        )
        return generator.generateKey()
    }

    private const val PLAIN_SIZE = 12 + 32 + 16
    private const val SECRET_ITERATIONS = 600_000
    private val MAGIC = "S1P1".toByteArray()
    private const val HEADER_SIZE = 4 + 1 + 4 + 16
    private const val INNER_SIZE = 12 + 32 + 16
    private const val SECRET_SIZE = HEADER_SIZE + 12 + INNER_SIZE + 16
    private val authenticators = BIOMETRIC_STRONG or DEVICE_CREDENTIAL

    private class KeyRecord(val header: ByteArray?, val secret: SecretBox?, val iv: ByteArray, val sealed: ByteArray)

    private fun parse(bytes: ByteArray): KeyRecord = when {
        bytes.size == PLAIN_SIZE -> KeyRecord(null, null, bytes.copyOfRange(0, 12), bytes.copyOfRange(12, bytes.size))
        bytes.size == SECRET_SIZE && bytes.copyOfRange(0, 4).contentEquals(MAGIC) -> {
            val header = bytes.copyOfRange(0, HEADER_SIZE)
            val kind = SecretKind.entries.getOrNull(bytes[4].toInt()) ?: invalid()
            val iterations = java.nio.ByteBuffer.wrap(bytes, 5, 4).int
            if (iterations !in 100_000..10_000_000) invalid()
            val salt = bytes.copyOfRange(9, HEADER_SIZE)
            KeyRecord(
                header,
                SecretBox(kind, iterations, salt, ByteArray(0)),
                bytes.copyOfRange(HEADER_SIZE, HEADER_SIZE + 12),
                bytes.copyOfRange(HEADER_SIZE + 12, bytes.size),
            )
        }
        else -> invalid()
    }

    fun secretKind(context: Context): SecretKind? = runCatching {
        val file = keyFile(context)
        if (!file.exists()) null else parse(file.readBytes()).secret?.kind
    }.getOrNull()

    private fun writeKeyFile(keyFile: File, bytes: ByteArray) {
        val temporary = File(keyFile.parentFile, keyFile.name + ".partial")
        try {
            FileOutputStream(temporary).use {
                it.write(bytes)
                it.fd.sync()
            }
            Files.move(temporary.toPath(), keyFile.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            Vault.syncFolder(keyFile.parentFile!!)
        } finally {
            temporary.delete()
        }
    }

    private fun wrappingKey(store: KeyStore): SecretKey = store.getKey(ALIAS, null) as? SecretKey ?: throw VaultKeyLost()

    private fun initialize(cipher: Cipher, mode: Int, key: SecretKey, iv: ByteArray? = null) {
        try {
            if (iv == null) cipher.init(mode, key) else cipher.init(mode, key, GCMParameterSpec(128, iv))
        } catch (error: KeyPermanentlyInvalidatedException) {
            throw VaultKeyLost()
        }
    }

    private fun header(kind: SecretKind, iterations: Int, salt: ByteArray): ByteArray =
        MAGIC + byteArrayOf(kind.ordinal.toByte()) + java.nio.ByteBuffer.allocate(4).putInt(iterations).array() + salt

    private fun derive(secret: CharArray, salt: ByteArray, iterations: Int): SecretKey {
        val spec = PBEKeySpec(secret, salt, iterations, 256)
        try {
            val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            return SecretKeySpec(bytes, "AES").also { bytes.fill(0) }
        } finally {
            spec.clearPassword()
        }
    }

    internal fun openInner(box: SecretBox, secret: CharArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, derive(secret, box.salt, box.iterations), GCMParameterSpec(128, box.box, 0, 12))
        cipher.updateAAD(header(box.kind, box.iterations, box.salt))
        return try {
            cipher.doFinal(box.box, 12, box.box.size - 12)
        } catch (error: GeneralSecurityException) {
            throw WrongSecret()
        }
    }

    internal fun sealInner(key: ByteArray, kind: SecretKind, secret: CharArray): SecretBox {
        val salt = ByteArray(16).also(SecureRandom()::nextBytes)
        val nonce = ByteArray(12).also(SecureRandom()::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, derive(secret, salt, SECRET_ITERATIONS), GCMParameterSpec(128, nonce))
        cipher.updateAAD(header(kind, SECRET_ITERATIONS, salt))
        return SecretBox(kind, SECRET_ITERATIONS, salt, nonce + cipher.doFinal(key))
    }

    suspend fun unlock(activity: FragmentActivity): UnlockResult {
        if (BiometricManager.from(activity).canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) invalid()
        val folder = folder(activity)
        val keyFile = keyFile(activity)
        val prepared = withContext(Dispatchers.IO) {
            if (!folder.isDirectory) {
                if (!folder.mkdirs()) invalid()
                Vault.syncFolder(folder.parentFile!!)
            }
            val store = keyStore()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            if (keyFile.exists()) {
                val record = parse(keyFile.readBytes())
                initialize(cipher, Cipher.DECRYPT_MODE, wrappingKey(store), record.iv)
                cipher to record
            } else {
                if (!folder.list().isNullOrEmpty()) throw VaultKeyLost()
                if (store.containsAlias(ALIAS)) store.deleteEntry(ALIAS)
                cipher.init(Cipher.ENCRYPT_MODE, createWrappingKey())
                cipher to null
            }
        }
        val cipher = authenticate(activity, prepared.first)
        return withContext(Dispatchers.IO) {
            val record = prepared.second
            when {
                record == null -> {
                    val fresh = ByteArray(32).also(SecureRandom()::nextBytes)
                    writeKeyFile(keyFile, cipher.iv + cipher.doFinal(fresh))
                    UnlockResult.Opened(Vault(folder, fresh).also { fresh.fill(0) }, null)
                }
                record.secret == null -> {
                    val key = try {
                        cipher.doFinal(record.sealed)
                    } catch (error: GeneralSecurityException) {
                        invalid()
                    }
                    if (key.size != 32) invalid()
                    UnlockResult.Opened(Vault(folder, key).also { key.fill(0) }, null)
                }
                else -> {
                    cipher.updateAAD(record.header)
                    val inner = try {
                        cipher.doFinal(record.sealed)
                    } catch (error: GeneralSecurityException) {
                        invalid()
                    }
                    if (inner.size != INNER_SIZE) invalid()
                    UnlockResult.NeedsSecret(record.secret.copy(box = inner))
                }
            }
        }
    }

    fun openWithSecret(context: Context, box: SecretBox, secret: CharArray): Vault {
        val key = openInner(box, secret)
        if (key.size != 32) invalid()
        return Vault(folder(context), key).also { key.fill(0) }
    }

    fun verify(box: SecretBox, secret: CharArray, vault: Vault): Boolean {
        val key = try {
            openInner(box, secret)
        } catch (error: WrongSecret) {
            return false
        }
        val current = vault.keyBytes()
        return java.security.MessageDigest.isEqual(key, current).also {
            key.fill(0)
            current.fill(0)
        }
    }

    suspend fun protect(activity: FragmentActivity, vault: Vault, kind: SecretKind?, secret: CharArray?): SecretBox? {
        val keyFile = keyFile(activity)
        val prepared = withContext(Dispatchers.Default) {
            val key = vault.keyBytes()
            try {
                val box = if (kind != null && secret != null) sealInner(key, kind, secret) else null
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                initialize(cipher, Cipher.ENCRYPT_MODE, wrappingKey(keyStore()))
                cipher to box
            } finally {
                key.fill(0)
            }
        }
        val cipher = authenticate(activity, prepared.first)
        val box = prepared.second
        withContext(Dispatchers.IO) {
            val bytes = if (box == null) {
                val key = vault.keyBytes()
                try {
                    cipher.iv + cipher.doFinal(key)
                } finally {
                    key.fill(0)
                }
            } else {
                val header = header(box.kind, box.iterations, box.salt)
                cipher.updateAAD(header)
                header + cipher.iv + cipher.doFinal(box.box)
            }
            writeKeyFile(keyFile, bytes)
        }
        return box
    }

    private suspend fun authenticate(activity: FragmentActivity, cipher: Cipher): Cipher =
        suspendCancellableCoroutine { continuation ->
            val prompt = BiometricPrompt(
                activity,
                ContextCompat.getMainExecutor(activity),
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        val unlocked = result.cryptoObject?.cipher
                        if (unlocked == null) {
                            continuation.resumeWithException(VaultException(VaultException.Kind.INVALID))
                        } else {
                            continuation.resume(unlocked)
                        }
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        val cancelled = errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                            errorCode == BiometricPrompt.ERROR_CANCELED ||
                            errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON
                        continuation.resumeWithException(if (cancelled) UnlockCancelled() else VaultException(VaultException.Kind.INVALID))
                    }
                },
            )
            val info = BiometricPrompt.PromptInfo.Builder()
                .setTitle(activity.getString(R.string.unlock_prompt))
                .setAllowedAuthenticators(authenticators)
                .build()
            prompt.authenticate(info, BiometricPrompt.CryptoObject(cipher))
            continuation.invokeOnCancellation { prompt.cancelAuthentication() }
        }
}
