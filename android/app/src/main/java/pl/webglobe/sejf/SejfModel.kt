package pl.webglobe.sejf

import android.app.Application
import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.webkit.MimeTypeMap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.AndroidViewModel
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
import java.io.IOException
import java.util.UUID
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
            val name = raw.replace('/', '_').trim().takeIf { Vault.validName(it) } ?: "file"
            return UriSource(resolver, uri, name)
        }
    }
}

enum class PreviewKind { IMAGE, PDF, TEXT, NONE }

class PreviewItem(val file: File?, val name: String, val kind: PreviewKind) {
    fun remove() {
        file?.parentFile?.deleteRecursively()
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

    fun unlock(activity: FragmentActivity) {
        if (unlocking) return
        unlocking = true
        unlockError = null
        val token = session
        viewModelScope.launch {
            try {
                val opened = Storage.unlock(activity)
                if (token == session) {
                    vault = opened
                    reload()
                    reloadNotes()
                    incoming?.let { receive(it) }
                }
            } catch (error: UnlockCancelled) {
                unlockError = null
            } catch (error: KeyPermanentlyInvalidatedException) {
                unlockError = R.string.unlock_invalidated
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
        if (unlocking) return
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

    fun lock() {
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
        notes = emptyList()
        loaded = false
        message = ""
        notesError = ""
        unlockError = null
        clearExports()
    }

    fun clearExports() {
        if (preview == null) Storage.exports(app).deleteRecursively()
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
        entries = current.entries()
        loaded = true
    }

    fun reloadNotes() {
        val current = vault ?: return
        try {
            notes = current.notes()
            notesError = ""
        } catch (error: Exception) {
            notesError = app.getString(R.string.notes_read_failed)
        }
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
        if (kind == PreviewKind.NONE) {
            preview = PreviewItem(null, entry.name, kind)
            return
        }
        cancelling = false
        previewing = true
        val token = session
        val folder = File(Storage.exports(app), UUID.randomUUID().toString())
        val item = PreviewItem(File(folder, entry.name), entry.name, kind)
        worker = viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    if (!folder.mkdirs()) invalid()
                    current.export(entry, item.file!!, checker())
                }
                coroutineContext.ensureActive()
                if (token == session) preview = item else item.remove()
            } catch (error: Throwable) {
                item.remove()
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
    }
}
