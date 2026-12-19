package pl.webglobe.sejf

import android.content.Context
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

object Storage {
    private const val ALIAS = "vault-v1"

    fun folder(context: Context): File = File(context.noBackupFilesDir, "S1")

    private fun keyFile(context: Context): File = File(context.noBackupFilesDir, "$ALIAS.key")

    fun exports(context: Context): File = File(context.cacheDir, "SejfExports")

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

    suspend fun unlock(activity: FragmentActivity): Vault {
        val authenticators = BIOMETRIC_STRONG or DEVICE_CREDENTIAL
        if (BiometricManager.from(activity).canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) invalid()
        val folder = folder(activity)
        val keyFile = keyFile(activity)
        val prepared = withContext(Dispatchers.IO) {
            if (!folder.isDirectory && !folder.mkdirs()) invalid()
            val store = keyStore()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            if (keyFile.exists()) {
                val bytes = keyFile.readBytes()
                if (bytes.size != 12 + 32 + 16) invalid()
                val key = store.getKey(ALIAS, null) as? SecretKey ?: invalid()
                cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, bytes, 0, 12))
                cipher to bytes.copyOfRange(12, bytes.size)
            } else {
                if (!folder.list().isNullOrEmpty()) invalid()
                if (store.containsAlias(ALIAS)) store.deleteEntry(ALIAS)
                cipher.init(Cipher.ENCRYPT_MODE, createWrappingKey())
                cipher to null
            }
        }
        val cipher = authenticate(activity, prepared.first, authenticators)
        return withContext(Dispatchers.IO) {
            val sealed = prepared.second
            val key = if (sealed != null) {
                cipher.doFinal(sealed)
            } else {
                val fresh = ByteArray(32).also(SecureRandom()::nextBytes)
                val wrapped = cipher.iv + cipher.doFinal(fresh)
                val temporary = File(keyFile.parentFile, keyFile.name + ".partial")
                temporary.writeBytes(wrapped)
                Files.move(temporary.toPath(), keyFile.toPath(), StandardCopyOption.ATOMIC_MOVE)
                fresh
            }
            if (key.size != 32) invalid()
            Vault(folder, key).also { key.fill(0) }
        }
    }

    private suspend fun authenticate(activity: FragmentActivity, cipher: Cipher, authenticators: Int): Cipher =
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
