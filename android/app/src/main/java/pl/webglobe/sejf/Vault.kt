package pl.webglobe.sejf

import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.nio.file.attribute.BasicFileAttributes
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.text.Collator
import java.text.Normalizer
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class VaultException(val kind: Kind) : Exception(kind.name) {
    enum class Kind { INVALID, NAME_CONFLICT }
}

fun invalid(): Nothing = throw VaultException(VaultException.Kind.INVALID)

fun InputStream.readUpTo(count: Int): ByteArray {
    val bytes = ByteArray(count)
    var filled = 0
    while (filled < count) {
        val read = read(bytes, filled, count - filled)
        if (read < 0) break
        filled += read
    }
    return if (filled == count) bytes else bytes.copyOf(filled)
}

interface ImportSource {
    val name: String
    fun open(): InputStream
    fun version(): FileVersion
}

data class FileVersion(val size: Long, val modified: Long, val identity: String) {
    val known: Boolean get() = size >= 0 && modified > 0
}

class FileSource(val file: File) : ImportSource {
    override val name: String get() = file.name
    override fun open(): InputStream = FileInputStream(file)
    override fun version(): FileVersion = Vault.fileVersion(file)
}

class Vault(val folder: File, key: ByteArray) {
    private val key: SecretKey = SecretKeySpec(key.copyOf(), "AES")
    private val random = SecureRandom()

    fun keyBytes(): ByteArray = key.encoded

    data class Entry(val file: File, val name: String, val size: Long)

    data class Listing(val entries: List<Entry>, val damaged: List<File>)

    data class NoteListing(val notes: List<Note>, val damaged: List<File>)

    private class Header(val name: String, val sealedName: ByteArray, val size: Long?)

    class ImportResult internal constructor(
        val entry: Entry,
        val duplicate: Boolean,
        internal val source: ImportSource,
        internal val original: FileVersion,
        internal val encrypted: FileVersion,
    )

    enum class MoveResult { MOVED, RETAINED }

    private object Different : Exception() {
        private fun readResolve(): Any = Different
    }

    data class Note(
        val id: UUID = UUID.randomUUID(),
        val title: String = "",
        val text: String = "",
        val modified: Long = System.currentTimeMillis(),
    ) {
        val isEmpty: Boolean get() = title.isBlank() && text.isBlank()

        fun label(untitled: String): String {
            val name = title.trim()
            if (name.isNotEmpty()) return name
            val first = text.trim().lineSequence().firstOrNull().orEmpty()
            return if (first.isEmpty()) untitled else first.take(80)
        }
    }

    companion object {
        const val CHUNK_SIZE = 1024 * 1024
        const val OVERHEAD = 28
        private const val MAXIMUM_LEGACY_BOX_SIZE = 25L * 1024 * 1024 + 28
        private val MARKER = byteArrayOf(0xff.toByte(), 0xff.toByte())
        private const val REFERENCE_DATE_SECONDS = 978_307_200.0
        const val MAXIMUM_NOTE_SIZE = 16L * 1024 * 1024
        const val MAXIMUM_NAME_BYTES = 255

        fun number(value: Long): ByteArray = ByteBuffer.allocate(8).putLong(value).array()

        fun fileVersion(file: File): FileVersion {
            val path = file.toPath()
            val info = try {
                Files.readAttributes(path, BasicFileAttributes::class.java, LinkOption.NOFOLLOW_LINKS)
            } catch (error: Exception) {
                invalid()
            }
            if (!info.isRegularFile || info.size() < 0) invalid()
            val modified = info.lastModifiedTime().toInstant().let { it.epochSecond * 1_000_000_000 + it.nano }
            return FileVersion(info.size(), modified, info.fileKey()?.toString().orEmpty())
        }

        fun discardInterruptedImports(folder: File) {
            val files = folder.listFiles() ?: return
            for (file in files) {
                if (!file.name.endsWith(".partial")) continue
                val stem = file.name.substringBefore('.')
                if (runCatching { UUID.fromString(stem) }.isSuccess) file.delete()
            }
        }

        fun finishMove(stored: ImportResult, check: () -> Unit = {}, trash: (ImportSource) -> Unit): MoveResult =
            try {
                check()
                val original = stored.source.version()
                if (!original.known || fileVersion(stored.entry.file) != stored.encrypted || original != stored.original) {
                    MoveResult.RETAINED
                } else {
                    check()
                    trash(stored.source)
                    MoveResult.MOVED
                }
            } catch (error: Exception) {
                MoveResult.RETAINED
            }

        fun validName(name: String): Boolean = name.isNotEmpty() && name != "." && name != ".." && !name.contains('/')

        fun safeName(raw: String): String {
            val cleaned = buildString {
                raw.codePoints().forEach { point ->
                    val type = Character.getType(point)
                    val invisible = type == Character.FORMAT.toInt() || type == Character.UNASSIGNED.toInt() ||
                        type == Character.PRIVATE_USE.toInt() || type == Character.SURROGATE.toInt()
                    val control = type == Character.CONTROL.toInt() || type == Character.LINE_SEPARATOR.toInt() ||
                        type == Character.PARAGRAPH_SEPARATOR.toInt()
                    if (!invisible) appendCodePoint(if (point == '/'.code || control) '_'.code else point)
                }
            }.trim()
            var name = cleaned
            if (name.toByteArray().size > MAXIMUM_NAME_BYTES) {
                val dot = name.lastIndexOf('.')
                val extension = if (dot > 0 && name.length - dot <= 16) name.substring(dot) else ""
                var stem = name.substring(0, name.length - extension.length)
                while (stem.isNotEmpty() && (stem + extension).toByteArray().size > MAXIMUM_NAME_BYTES) {
                    stem = stem.substring(0, stem.offsetByCodePoints(stem.length, -1))
                }
                name = stem.trimEnd() + extension
            }
            return name.takeIf { validName(it) } ?: "file"
        }

        fun syncFolder(folder: File) {
            FileChannel.open(folder.toPath(), StandardOpenOption.READ).use { it.force(true) }
        }

        fun removeDamaged(folder: File, file: File) {
            if (file.parentFile?.canonicalFile != folder.canonicalFile) invalid()
            if (!file.name.endsWith(".s1") && !file.name.endsWith(".s1note")) invalid()
            if (!file.delete()) invalid()
            syncFolder(folder)
        }
    }

    private fun seal(data: ByteArray, aad: ByteArray, length: Int = data.size): ByteArray {
        val nonce = ByteArray(12).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, nonce))
        cipher.updateAAD(aad)
        return nonce + cipher.doFinal(data, 0, length)
    }

    private fun open(box: ByteArray, aad: ByteArray): ByteArray {
        if (box.size < OVERHEAD) invalid()
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, box, 0, 12))
            cipher.updateAAD(aad)
            cipher.doFinal(box, 12, box.size - 12)
        } catch (error: GeneralSecurityException) {
            invalid()
        }
    }

    private fun exact(input: InputStream, count: Int, check: () -> Unit = {}): ByteArray {
        check()
        val bytes = input.readUpTo(count)
        if (bytes.size != count) invalid()
        return bytes
    }

    private fun header(input: FileInputStream, id: File): Header {
        var length = exact(input, 2)
        var context = id.name.toByteArray()
        var size: Long? = null
        if (length.contentEquals(MARKER)) {
            val bytes = exact(input, 8)
            size = ByteBuffer.wrap(bytes).long
            if (size < 0) invalid()
            context += MARKER + bytes
            length = exact(input, 2)
        }
        val count = (length[0].toInt() and 0xff) * 256 + (length[1].toInt() and 0xff)
        if (count !in 29..2048) invalid()
        val sealed = exact(input, count)
        val bytes = open(sealed, context)
        val name = String(bytes, Charsets.UTF_8)
        if (!validName(name) || !name.toByteArray().contentEquals(bytes)) invalid()
        return Header(name, sealed, size)
    }

    private fun entry(file: File): Entry = FileInputStream(file).use { input ->
        val info = header(input, file)
        info.size?.let { return@use Entry(file, info.name, it) }
        val start = input.channel.position()
        val end = input.channel.size()
        if (end < start + OVERHEAD) invalid()
        Entry(file, info.name, end - start - OVERHEAD)
    }

    fun listing(): Listing {
        val files = folder.listFiles() ?: invalid()
        val collator = Collator.getInstance().apply { strength = Collator.SECONDARY }
        val entries = mutableListOf<Entry>()
        val damaged = mutableListOf<File>()
        for (file in files.filter { it.name.endsWith(".s1") }) {
            try {
                entries += entry(file)
            } catch (error: VaultException) {
                damaged += file
            } catch (error: IOException) {
                damaged += file
            }
        }
        return Listing(entries.sortedWith { a, b -> collator.compare(a.name, b.name) }, damaged.sortedBy { it.name })
    }

    fun entries(): List<Entry> = listing().entries

    private fun chunks(size: Long, check: () -> Unit, action: (Long, Int) -> Unit) {
        var offset = 0L
        while (offset < size) {
            check()
            val count = minOf(CHUNK_SIZE.toLong(), size - offset).toInt()
            action(offset, count)
            offset += count
        }
    }

    private fun decrypt(file: File, id: File, check: () -> Unit, consume: (ByteArray) -> Unit) {
        FileInputStream(file).use { input ->
            val info = header(input, id)
            val size = info.size
            if (size != null) {
                chunks(size, check) { offset, count ->
                    consume(open(exact(input, count + OVERHEAD), info.sealedName + number(offset)))
                }
            } else {
                val start = input.channel.position()
                val end = input.channel.size()
                if (end < start || end - start > MAXIMUM_LEGACY_BOX_SIZE) invalid()
                consume(open(exact(input, (end - start).toInt()), info.sealedName))
            }
            if (input.read() != -1) invalid()
        }
    }

    private fun measure(source: ImportSource, check: () -> Unit): Long {
        val buffer = ByteArray(CHUNK_SIZE)
        var total = 0L
        source.open().use { input ->
            while (true) {
                check()
                val read = input.read(buffer)
                if (read < 0) break
                total += read
            }
        }
        return total
    }

    fun store(source: ImportSource, check: () -> Unit = {}, progress: (Double) -> Unit = {}): ImportResult {
        check()
        if (!validName(source.name)) invalid()
        val list = entries()
        val original = source.version()
        val size = if (original.size >= 0) original.size else measure(source, check)
        for (candidate in list) {
            if (candidate.size != size) continue
            check()
            val encrypted = fileVersion(candidate.file)
            if (matches(source, candidate, check)) {
                if (source.version() != original || fileVersion(candidate.file) != encrypted) invalid()
                return ImportResult(candidate, true, source, original, encrypted)
            }
        }
        val wanted = Normalizer.normalize(source.name, Normalizer.Form.NFC)
        if (list.any { Normalizer.normalize(it.name, Normalizer.Form.NFC).equals(wanted, ignoreCase = true) }) {
            throw VaultException(VaultException.Kind.NAME_CONFLICT)
        }
        val target = File(folder, UUID.randomUUID().toString().uppercase() + ".s1")
        val temporary = File(folder, target.name + ".partial")
        val prefix = MARKER + number(size)
        val name = seal(source.name.toByteArray(), target.name.toByteArray() + prefix)
        if (name.size > 2048) invalid()
        val length = byteArrayOf((name.size / 256).toByte(), (name.size % 256).toByte())
        try {
            if (!temporary.createNewFile()) invalid()
            source.open().use { input ->
                FileOutputStream(temporary).use { output ->
                    output.write(prefix + length + name)
                    chunks(size, check) { offset, count ->
                        val data = exact(input, count)
                        output.write(seal(data, name + number(offset)))
                        progress(0.5 * (offset + count) / size)
                    }
                    if (input.read() != -1) invalid()
                    output.fd.sync()
                }
            }
            var verified = 0L
            source.open().use { input ->
                decrypt(temporary, target, check) { data ->
                    if (!exact(input, data.size).contentEquals(data)) invalid()
                    verified += data.size
                    progress(0.5 + 0.5 * verified / size)
                }
                if (input.read() != -1) invalid()
            }
            if (verified != size || source.version() != original) invalid()
            check()
            Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
            syncFolder(folder)
        } finally {
            temporary.delete()
        }
        return ImportResult(Entry(target, source.name, size), false, source, original, fileVersion(target))
    }

    private fun matches(source: ImportSource, entry: Entry, check: () -> Unit): Boolean =
        source.open().use { input ->
            try {
                decrypt(entry.file, entry.file, check) { data ->
                    val part = input.readUpTo(data.size)
                    if (!part.contentEquals(data)) throw Different
                }
                input.read() == -1
            } catch (error: Different) {
                false
            }
        }

    fun export(entry: Entry, output: OutputStream, check: () -> Unit = {}) {
        decrypt(entry.file, entry.file, check) { output.write(it) }
        check()
        output.flush()
    }

    fun export(entry: Entry, target: File, check: () -> Unit = {}) {
        if (!target.createNewFile()) invalid()
        try {
            FileOutputStream(target).use { export(entry, it, check) }
        } catch (error: Throwable) {
            target.delete()
            throw error
        }
    }

    fun remove(entry: Entry) {
        if (!entry.file.delete()) invalid()
        syncFolder(folder)
    }

    private fun noteFile(id: UUID) = File(folder, id.toString().uppercase() + ".s1note")

    private fun encode(note: Note): ByteArray = JSONObject()
        .put("id", note.id.toString().uppercase())
        .put("title", note.title)
        .put("text", note.text)
        .put("modified", note.modified / 1000.0 - REFERENCE_DATE_SECONDS)
        .toString()
        .toByteArray()

    private fun decode(bytes: ByteArray): Note {
        val json = try {
            JSONObject(String(bytes, Charsets.UTF_8))
        } catch (error: Exception) {
            invalid()
        }
        return try {
            Note(
                id = UUID.fromString(json.getString("id")),
                title = json.getString("title"),
                text = json.getString("text"),
                modified = Math.round((json.getDouble("modified") + REFERENCE_DATE_SECONDS) * 1000),
            )
        } catch (error: Exception) {
            invalid()
        }
    }

    fun saveNote(note: Note) {
        if (note.isEmpty) invalid()
        val file = noteFile(note.id)
        val temporary = File(folder, file.name + ".partial")
        try {
            val sealed = seal(encode(note), file.name.toByteArray())
            if (sealed.size > MAXIMUM_NOTE_SIZE) invalid()
            FileOutputStream(temporary).use {
                it.write(sealed)
                it.fd.sync()
            }
            Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            syncFolder(folder)
        } finally {
            temporary.delete()
        }
    }

    private fun note(file: File): Note {
        if (file.length() > MAXIMUM_NOTE_SIZE) invalid()
        val note = decode(open(file.readBytes(), file.name.toByteArray()))
        if (noteFile(note.id).name != file.name) invalid()
        return note
    }

    fun noteListing(): NoteListing {
        val files = folder.listFiles() ?: invalid()
        val notes = mutableListOf<Note>()
        val damaged = mutableListOf<File>()
        for (file in files.filter { it.name.endsWith(".s1note") }) {
            try {
                notes += note(file)
            } catch (error: VaultException) {
                damaged += file
            } catch (error: IOException) {
                damaged += file
            }
        }
        return NoteListing(notes.sortedByDescending { it.modified }, damaged.sortedBy { it.name })
    }

    fun notes(): List<Note> = noteListing().notes

    fun deleteNote(id: UUID) {
        if (!noteFile(id).delete()) invalid()
        syncFolder(folder)
    }
}
