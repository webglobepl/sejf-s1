package pl.webglobe.sejf

import android.app.Activity
import android.app.Application
import android.content.BroadcastReceiver
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.PersistableBundle
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.system.Os
import android.system.OsConstants
import android.webkit.MimeTypeMap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlin.coroutines.coroutineContext

class UriSource(private val resolver: ContentResolver, val uri: Uri, override val name: String) : ImportSource {
    override fun open() = resolver.openInputStream(uri) ?: invalid()

    override fun version(): FileVersion {
        resolver.query(uri, null, null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) invalid()
            fun long(column: String): Long? {
                val index = cursor.getColumnIndex(column)
                return if (index >= 0 && !cursor.isNull(index)) cursor.getLong(index) else null
            }
            return FileVersion(
                long(OpenableColumns.SIZE) ?: -1,
                long(DocumentsContract.Document.COLUMN_LAST_MODIFIED) ?: 0,
                uri.toString(),
            )
        }
        return FileVersion(-1, 0, uri.toString())
    }

    fun deletable(context: Context): Boolean = runCatching {
        DocumentsContract.isDocumentUri(context, uri) &&
            resolver.query(uri, arrayOf(DocumentsContract.Document.COLUMN_FLAGS), null, null, null)?.use {
                it.moveToFirst() && it.getInt(0) and DocumentsContract.Document.FLAG_SUPPORTS_DELETE != 0
            } ?: false
    }.getOrDefault(false)

    companion object {
        fun from(resolver: ContentResolver, uri: Uri): UriSource {
            val display = runCatching {
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                    if (it.moveToFirst() && !it.isNull(0)) it.getString(0) else null
                }
            }.getOrNull()
            val raw = display ?: uri.lastPathSegment?.substringAfterLast('/') ?: ""
            return UriSource(resolver, uri, Vault.safeName(raw))
        }
    }
}

enum class PreviewKind { IMAGE, PDF, TEXT, NONE, TOO_LARGE }

class PreviewItem(val descriptor: ParcelFileDescriptor?, val name: String, val kind: PreviewKind) {
    fun remove() {
        runCatching { descriptor?.close() }
    }
}

const val PREVIEW_LIMIT = 256L * 1024 * 1024
const val IDLE_LOCK = 5 * 60 * 1000L

fun decryptToMemory(vault: Vault, entry: Vault.Entry, check: () -> Unit): ParcelFileDescriptor {
    val raw = Os.memfd_create("preview", 0)
    try {
        val descriptor = ParcelFileDescriptor.dup(raw)
        try {
            vault.export(entry, FileOutputStream(descriptor.fileDescriptor), check)
            Os.lseek(descriptor.fileDescriptor, 0, OsConstants.SEEK_SET)
            return descriptor
        } catch (error: Throwable) {
            descriptor.close()
            throw error
        }
    } finally {
        Os.close(raw)
    }
}

class PendingImport(val source: UriSource, val copyOnly: Boolean, val shared: Boolean)

fun mimeType(name: String): String {
    val extension = name.substringAfterLast('.', "").lowercase()
    return MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension) ?: "application/octet-stream"
}

class SejfModel(application: Application) : AndroidViewModel(application) {
    private val app get() = getApplication<Application>()
    private val settings = application.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var dark by mutableStateOf(settings.getBoolean("dark", true))
        private set

    fun toggleTheme() {
        dark = !dark
        settings.edit { putBoolean("dark", dark) }
    }

    var vault by mutableStateOf<Vault?>(null)
        private set
    var unlocking by mutableStateOf(false)
        private set
    var unlockError by mutableStateOf<Int?>(null)
        private set
    var incoming by mutableStateOf<Uri?>(null)
        private set
    var entries by mutableStateOf(emptyList<Vault.Entry>())
        private set
    var damaged by mutableStateOf(emptyList<File>())
        private set
    var keyLost by mutableStateOf(false)
        private set
    var resetting by mutableStateOf(false)

    var erasing by mutableStateOf(false)
    var secretKind by mutableStateOf(Storage.secretKind(application))
        private set
    var needsSecret by mutableStateOf<SecretKind?>(null)
        private set
    var secretError by mutableStateOf<String?>(null)
        private set
    var checkingSecret by mutableStateOf(false)
        private set
    var settingsOpen by mutableStateOf(false)
    var settingsMessage by mutableStateOf<String?>(null)
    var securing by mutableStateOf(false)
        private set
    private var pendingSecret: SecretBox? = null
    private var activeSecret: SecretBox? = null
    var loaded by mutableStateOf(false)
        private set
    var message by mutableStateOf("")
    var worker by mutableStateOf<Job?>(null)
        private set
    var progress by mutableStateOf<Double?>(null)
        private set
    var previewing by mutableStateOf(false)
        private set
    var cancelling by mutableStateOf(false)
        private set
    var moving by mutableStateOf<File?>(null)
        private set
    var pending by mutableStateOf<PendingImport?>(null)
    var removing by mutableStateOf<Vault.Entry?>(null)
    var preview by mutableStateOf<PreviewItem?>(null)
        private set
    var exporting by mutableStateOf<Vault.Entry?>(null)

    var notes by mutableStateOf(emptyList<Vault.Note>())
        private set
    var notesError by mutableStateOf("")
        private set
    var editing by mutableStateOf<Vault.Note?>(null)
    var removingNote by mutableStateOf<Vault.Note?>(null)

    var awaitingExternal = false
    private var session = 0
    private var backgroundLock: Job? = null
    private var idleLock: Job? = null
    private var copied = false
    private val clipboard = application.getSystemService(ClipboardManager::class.java)

    private val screenOff = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (unlocking || securing) return
            backgroundLock?.cancel()
            backgroundLock = null
            awaitingExternal = false
            if (vault != null) lock()
        }
    }

    private val clipChanged = ClipboardManager.OnPrimaryClipChangedListener {
        if (vault == null || !foreground()) return@OnPrimaryClipChangedListener
        copied = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                val clip = clipboard.primaryClip ?: return@runCatching
                if (clip.description.extras?.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE) != true) {
                    clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
                    clipboard.setPrimaryClip(clip)
                }
            }
        }
    }

    init {
        ContextCompat.registerReceiver(application, screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF), ContextCompat.RECEIVER_NOT_EXPORTED)
        clipboard.addPrimaryClipChangedListener(clipChanged)
    }

    private fun foreground(): Boolean =
        ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)

    fun touched() {
        if (vault == null) return
        idleLock?.cancel()
        idleLock = viewModelScope.launch {
            delay(IDLE_LOCK)
            if (worker != null || moving != null || securing) touched() else lock()
        }
    }

    fun unlock(activity: FragmentActivity) {
        if (unlocking) return
        unlocking = true
        unlockError = null
        keyLost = false
        val token = session
        viewModelScope.launch {
            try {
                when (val result = Storage.unlock(activity)) {
                    is UnlockResult.Opened -> if (token == session && foreground()) open(result.vault, null)
                    is UnlockResult.NeedsSecret -> if (token == session && foreground()) {
                        pendingSecret = result.secret
                        needsSecret = result.secret.kind
                        secretError = null
                    } else {
                        result.secret.clear()
                    }
                }
            } catch (error: UnlockCancelled) {
                unlockError = null
            } catch (error: VaultKeyLost) {
                unlockError = R.string.unlock_invalidated
                keyLost = true
            } catch (error: KeyPermanentlyInvalidatedException) {
                unlockError = R.string.unlock_invalidated
                keyLost = true
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                unlockError = R.string.unlock_failed
            } finally {
                unlocking = false
            }
        }
    }

    fun onBackground() {
        if (unlocking || securing) return
        if (awaitingExternal) {
            backgroundLock?.cancel()
            backgroundLock = viewModelScope.launch {
                delay(3 * 60 * 1000L)
                awaitingExternal = false
                lock()
            }
        } else {
            lock()
        }
    }

    fun onForeground() {
        backgroundLock?.cancel()
        backgroundLock = null
    }

    private fun open(opened: Vault, secret: SecretBox?) {
        vault = opened
        activeSecret = secret
        secretKind = Storage.secretKind(app)
        reload()
        reloadNotes()
        touched()
        incoming?.let { receive(it) }
    }

    private fun retryDelay(): Long {
        val failures = settings.getInt("secret_failures", 0)
        if (failures < 5) return 0
        val wait = minOf(30_000L shl minOf(failures - 5, 7), 60 * 60 * 1000L)
        return (settings.getLong("secret_failed_at", 0) + wait - System.currentTimeMillis()).coerceAtLeast(0)
    }

    fun submitSecret(text: String) {
        val box = pendingSecret ?: return
        if (checkingSecret) return
        val wait = retryDelay()
        if (wait > 0) {
            secretError = app.getString(R.string.secret_wait, (wait + 999) / 1000)
            return
        }
        checkingSecret = true
        secretError = null
        val token = session
        viewModelScope.launch {
            val secret = text.toCharArray()
            try {
                val opened = withContext(Dispatchers.Default) { Storage.openWithSecret(app, box, secret) }
                settings.edit { remove("secret_failures").remove("secret_failed_at") }
                if (token == session) {
                    pendingSecret = null
                    needsSecret = null
                    open(opened, box)
                }
            } catch (error: WrongSecret) {
                val failures = settings.getInt("secret_failures", 0) + 1
                settings.edit {
                    putInt("secret_failures", failures)
                    putLong("secret_failed_at", System.currentTimeMillis())
                }
                if (token == session) {
                    val delay = retryDelay()
                    secretError = if (delay > 0) {
                        app.getString(R.string.secret_wait, (delay + 999) / 1000)
                    } else {
                        app.getString(if (box.kind == SecretKind.PIN) R.string.wrong_pin else R.string.wrong_password)
                    }
                }
            } catch (error: Exception) {
                if (token == session) secretError = app.getString(R.string.unlock_failed)
            } finally {
                secret.fill(' ')
                checkingSecret = false
            }
        }
    }

    fun cancelSecret() {
        pendingSecret?.clear()
        pendingSecret = null
        needsSecret = null
        secretError = null
    }

    fun validSecret(kind: SecretKind, text: String): Boolean = when (kind) {
        SecretKind.PIN -> text.length in 6..32 && text.all { it in '0'..'9' }
        SecretKind.PASSWORD -> text.length in 8..256
    }

    fun changeSecret(activity: FragmentActivity, current: String?, kind: SecretKind?, next: String?, onSuccess: () -> Unit) {
        val opened = vault ?: return
        if (securing) return
        securing = true
        settingsMessage = null
        val token = session
        viewModelScope.launch {
            val currentChars = current?.toCharArray()
            val nextChars = next?.toCharArray()
            try {
                val active = activeSecret
                if (active != null) {
                    val valid = currentChars != null &&
                        withContext(Dispatchers.Default) { Storage.verify(active, currentChars, opened) }
                    if (!valid) {
                        settingsMessage = app.getString(if (active.kind == SecretKind.PIN) R.string.wrong_pin else R.string.wrong_password)
                        return@launch
                    }
                }
                val box = Storage.protect(activity, opened, kind, nextChars)
                if (token == session) {
                    activeSecret = box
                    secretKind = Storage.secretKind(app)
                    settingsMessage = app.getString(if (box == null) R.string.secret_removed else R.string.secret_saved)
                    onSuccess()
                }
            } catch (error: UnlockCancelled) {
                settingsMessage = null
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (token == session) settingsMessage = app.getString(R.string.secret_failed)
            } finally {
                currentChars?.fill(' ')
                nextChars?.fill(' ')
                securing = false
            }
        }
    }

    fun resetVault() {
        resetting = false
        if (vault != null || unlocking) return
        cancelSecret()
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { Storage.reset(app) }
                settings.edit { remove("secret_failures").remove("secret_failed_at") }
                secretKind = null
                keyLost = false
                unlockError = null
            } catch (error: Exception) {
                unlockError = R.string.reset_failed
            }
        }
    }

    fun eraseApp(activity: Activity) {
        erasing = false
        if (vault != null || unlocking) return
        cancelSecret()
        HiddenApps.wipeProfile(activity)
        viewModelScope.launch {
            withContext(Dispatchers.IO) { Storage.erase(app) }
            AppLanguage.forget(app)
            activity.startActivity(
                Intent(Intent.ACTION_DELETE, Uri.parse("package:" + app.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            activity.finishAndRemoveTask()
            Runtime.getRuntime().exit(0)
        }
    }

    fun lock() {
        cancelSecret()
        activeSecret = null
        settingsOpen = false
        settingsMessage = null
        idleLock?.cancel()
        idleLock = null
        if (copied) {
            copied = false
            runCatching { clipboard.clearPrimaryClip() }
        }
        worker?.cancel()
        worker = null
        progress = null
        previewing = false
        cancelling = false
        moving = null
        preview?.remove()
        preview = null
        incoming = null
        pending = null
        removing = null
        exporting = null
        editing = null
        removingNote = null
        session += 1
        vault = null
        entries = emptyList()
        damaged = emptyList()
        notes = emptyList()
        loaded = false
        message = ""
        notesError = ""
        unlockError = null
        Storage.exports(app).deleteRecursively()
    }

    fun receive(uri: Uri) {
        if (vault == null) {
            incoming = uri
            return
        }
        incoming = null
        if (pending != null || worker != null || moving != null) {
            message = app.getString(R.string.busy_incoming)
            return
        }
        message = ""
        try {
            pending = PendingImport(UriSource.from(app.contentResolver, uri), copyOnly = true, shared = true)
        } catch (error: Exception) {
            report(error)
        }
    }

    fun picked(uri: Uri?) {
        uri ?: return
        message = ""
        try {
            val source = UriSource.from(app.contentResolver, uri)
            pending = PendingImport(source, copyOnly = !source.deletable(app), shared = false)
        } catch (error: Exception) {
            report(error)
        }
    }

    private fun reload() {
        val current = vault ?: return
        loaded = false
        val listing = current.listing()
        entries = listing.entries
        damaged = listing.damaged + damaged.filter { it.name.endsWith(".s1note") }
        loaded = true
    }

    fun reloadNotes() {
        val current = vault ?: return
        try {
            val listing = current.noteListing()
            notes = listing.notes
            damaged = damaged.filter { it.name.endsWith(".s1") } + listing.damaged
            notesError = ""
        } catch (error: Exception) {
            notesError = app.getString(R.string.notes_read_failed)
        }
    }

    fun removeDamaged(file: File) = attempt {
        val current = vault ?: return@attempt
        Vault.removeDamaged(current.folder, file)
        reload()
        reloadNotes()
    }

    fun deleteNote(note: Vault.Note) {
        try {
            vault?.deleteNote(note.id)
            reloadNotes()
        } catch (error: Exception) {
            notesError = app.getString(R.string.delete_note_failed)
        }
    }

    fun refresh() = attempt { reload() }

    fun remove(entry: Vault.Entry) = attempt {
        vault?.remove(entry)
        reload()
    }

    fun cancel() {
        cancelling = true
        worker?.cancel()
    }

    private suspend fun checker(): () -> Unit {
        val context = coroutineContext
        return { context.ensureActive() }
    }

    fun importFile(request: PendingImport, move: Boolean) {
        pending = null
        val current = vault ?: return
        message = ""
        progress = 0.0
        cancelling = false
        val token = session
        worker = viewModelScope.launch {
            try {
                val stored = withContext(Dispatchers.IO) {
                    val check = checker()
                    var last = 0.0
                    current.store(request.source, check) { value ->
                        if (value - last >= 0.01) {
                            last = value
                            viewModelScope.launch { if (token == session && worker != null) progress = value }
                        }
                    }
                }
                reload()
                val saved = if (stored.duplicate) {
                    app.getString(R.string.duplicate, stored.entry.name)
                } else {
                    app.getString(R.string.saved)
                }
                if (!move || request.copyOnly) {
                    message = saved + " " + app.getString(R.string.original_stays)
                } else {
                    moveOriginal(stored, saved)
                }
            } catch (error: Throwable) {
                if (token == session) report(error)
            } finally {
                if (token == session) {
                    worker = null
                    progress = null
                    cancelling = false
                }
            }
        }
    }

    private fun moveOriginal(stored: Vault.ImportResult, saved: String) {
        moving = stored.entry.file
        val token = session
        viewModelScope.launch {
            val status = withContext(Dispatchers.IO + NonCancellable) {
                Vault.finishMove(stored) { source ->
                    val uri = (source as UriSource).uri
                    if (!DocumentsContract.deleteDocument(app.contentResolver, uri)) invalid()
                }
            }
            if (token != session) return@launch
            moving = null
            message = saved + " " + app.getString(
                if (status == Vault.MoveResult.MOVED) R.string.original_deleted else R.string.original_kept,
            )
        }
    }

    fun open(entry: Vault.Entry) {
        val current = vault ?: return
        val mime = mimeType(entry.name)
        val kind = when {
            mime.startsWith("image/") -> PreviewKind.IMAGE
            mime == "application/pdf" -> PreviewKind.PDF
            mime.startsWith("text/") || mime in setOf("application/json", "application/xml") -> PreviewKind.TEXT
            else -> PreviewKind.NONE
        }
        message = ""
        if (kind == PreviewKind.NONE || entry.size > PREVIEW_LIMIT) {
            preview = PreviewItem(null, entry.name, if (kind == PreviewKind.NONE) kind else PreviewKind.TOO_LARGE)
            return
        }
        cancelling = false
        previewing = true
        val token = session
        worker = viewModelScope.launch {
            var item: PreviewItem? = null
            try {
                val descriptor = withContext(Dispatchers.IO) { decryptToMemory(current, entry, checker()) }
                item = PreviewItem(descriptor, entry.name, kind)
                coroutineContext.ensureActive()
                if (token == session) preview = item else item.remove()
            } catch (error: Throwable) {
                item?.remove()
                if (token == session) report(error)
            } finally {
                if (token == session) {
                    worker = null
                    previewing = false
                    cancelling = false
                }
            }
        }
    }

    fun closePreview() {
        preview?.remove()
        preview = null
    }

    fun export(entry: Vault.Entry, target: Uri?) {
        exporting = null
        val current = vault ?: return
        target ?: return
        message = ""
        cancelling = false
        previewing = false
        val token = session
        worker = viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val check = checker()
                    try {
                        val output = app.contentResolver.openOutputStream(target, "wt") ?: invalid()
                        output.use { current.export(entry, it, check) }
                    } catch (error: Throwable) {
                        withContext(NonCancellable) {
                            runCatching { DocumentsContract.deleteDocument(app.contentResolver, target) }
                        }
                        throw error
                    }
                }
                if (token == session) message = app.getString(R.string.exported)
            } catch (error: Throwable) {
                if (token == session) report(error)
            } finally {
                if (token == session) {
                    worker = null
                    cancelling = false
                }
            }
        }
    }

    private fun report(error: Throwable) {
        message = app.getString(
            when {
                error is VaultException && error.kind == VaultException.Kind.NAME_CONFLICT -> R.string.name_conflict
                error is CancellationException -> R.string.cancelled
                error is IOException && error.message.orEmpty().contains("ENOSPC") -> R.string.no_space
                else -> R.string.failed
            },
        )
    }

    private fun attempt(action: () -> Unit) {
        message = ""
        try {
            action()
        } catch (error: Exception) {
            report(error)
        }
    }

    override fun onCleared() {
        lock()
        runCatching { app.unregisterReceiver(screenOff) }
        clipboard.removePrimaryClipChangedListener(clipChanged)
    }
}
