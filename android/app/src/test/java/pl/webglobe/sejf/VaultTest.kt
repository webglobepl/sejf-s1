package pl.webglobe.sejf

import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.security.SecureRandom
import java.util.UUID

class VaultTest {
    private lateinit var root: File
    private lateinit var vault: Vault
    private val chunk = Vault.CHUNK_SIZE

    private fun randomKey() = ByteArray(32).also(SecureRandom()::nextBytes)

    private fun rejects(action: () -> Unit) {
        try {
            action()
        } catch (error: Exception) {
            return
        }
        fail("Expected failure")
    }

    private fun contains(haystack: ByteArray, needle: ByteArray): Boolean =
        (0..haystack.size - needle.size).any { start -> needle.indices.all { haystack[start + it] == needle[it] } }

    @Before
    fun setUp() {
        root = Files.createTempDirectory("sejf").toFile()
        vault = Vault(root, randomKey())
    }

    @After
    fun tearDown() {
        root.deleteRecursively()
    }

    @Test
    fun roundTripAndCorruption() {
        val source = File(root, "zażółć.txt")
        val target = File(root, "test.out")
        for (size in listOf(0, 1, chunk - 1, chunk, chunk + 1, 25 * chunk, 25 * chunk + 1, 64 * chunk + 19)) {
            val data = ByteArray(size) { 42 }
            source.writeBytes(data)
            vault.store(FileSource(source))
            val list = vault.entries()
            assertEquals(1, list.size)
            assertEquals(source.name, list[0].name)
            val entry = list[0]
            vault.export(entry, target)
            assertArrayEquals(data, target.readBytes())
            rejects { vault.export(entry, target) }
            target.delete()
            Vault(root, randomKey()).listing().let {
                assertTrue(it.entries.isEmpty())
                assertEquals(listOf(entry.file), it.damaged)
            }
            val bytes = entry.file.readBytes()
            assertFalse(contains(bytes, entry.name.toByteArray()))
            fun damaged(record: ByteArray) {
                entry.file.writeBytes(record)
                rejects { vault.export(entry, target) }
                assertFalse(target.exists())
            }
            damaged(bytes.copyOf(bytes.size - 1))
            damaged(bytes + byteArrayOf(1))
            if (size == 25 * chunk) {
                val start = 12 + (bytes[10].toInt() and 0xff) * 256 + (bytes[11].toInt() and 0xff)
                val block = chunk + 28
                val swapped = bytes.copyOfRange(0, start) +
                    bytes.copyOfRange(start + block, start + 2 * block) +
                    bytes.copyOfRange(start, start + block) +
                    bytes.copyOfRange(start + 2 * block, bytes.size)
                damaged(swapped)
                damaged(bytes.copyOf(bytes.size - block))
            }
            val flipped = bytes.copyOf()
            flipped[flipped.size - 1] = (flipped[flipped.size - 1].toInt() xor 1).toByte()
            damaged(flipped)
            flipped[9] = (flipped[9].toInt() xor 1).toByte()
            damaged(flipped)
            entry.file.delete()
        }
    }

    @Test
    fun legacyFormatAndCleanup() {
        val key = randomKey()
        val legacyVault = Vault(root, key)
        val oldFile = File(root, "legacy.s1")
        val original = "prywatny dokument".toByteArray()
        val cipher = { data: ByteArray, aad: ByteArray ->
            val nonce = ByteArray(12).also(SecureRandom()::nextBytes)
            val c = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
            c.init(javax.crypto.Cipher.ENCRYPT_MODE, javax.crypto.spec.SecretKeySpec(key, "AES"), javax.crypto.spec.GCMParameterSpec(128, nonce))
            c.updateAAD(aad)
            nonce + c.doFinal(data)
        }
        val name = cipher("zażółć.txt".toByteArray(), oldFile.name.toByteArray())
        val body = cipher(original, name)
        oldFile.writeBytes(byteArrayOf(0, name.size.toByte()) + name + body)
        val old = legacyVault.entries().single()
        val target = File(root, "test.out")
        legacyVault.export(old, target)
        assertArrayEquals(original, target.readBytes())
        target.delete()

        val partial = File(root, UUID.randomUUID().toString().uppercase() + ".s1.partial")
        partial.writeBytes(ByteArray(0))
        val foreign = File(root, "keep.s1.partial")
        foreign.writeBytes(ByteArray(0))
        Vault.discardInterruptedImports(root)
        assertFalse(partial.exists())
        assertTrue(foreign.exists() && oldFile.exists())
        foreign.delete()
    }

    @Test
    fun duplicatesConflictsAndMoves() {
        val original = "prywatny dokument".toByteArray()
        val source = File(root, "zażółć.txt")
        source.writeBytes(original)
        val first = vault.store(FileSource(source))
        assertFalse(first.duplicate)
        val duplicate = vault.store(FileSource(source))
        assertTrue(duplicate.duplicate && duplicate.entry.file == first.entry.file)
        val renamed = File(root, "inna-nazwa.txt")
        renamed.writeBytes(original)
        val same = vault.store(FileSource(renamed))
        assertTrue(same.duplicate && same.entry.file == first.entry.file)
        val changed = original.copyOf().also { it[0] = (it[0].toInt() xor 1).toByte() }
        source.writeBytes(changed)
        try {
            vault.store(FileSource(source))
            fail("Expected name conflict")
        } catch (error: VaultException) {
            assertEquals(VaultException.Kind.NAME_CONFLICT, error.kind)
        }
        assertEquals(1, vault.entries().size)
        assertEquals(Vault.MoveResult.RETAINED, Vault.finishMove(duplicate) { fail("Changed file") })
        assertEquals(Vault.MoveResult.RETAINED, Vault.finishMove(same) { throw SecurityException() })
        assertTrue(renamed.exists())
        val bin = File(root, "test-bin")
        assertEquals(Vault.MoveResult.MOVED, Vault.finishMove(same) { assertTrue((it as FileSource).file.renameTo(bin)) })
        assertFalse(renamed.exists())
        assertArrayEquals(original, bin.readBytes())
    }

    @Test
    fun repeatedImportCorruptedCopyAndCancellation() {
        val fresh = File(root, "fresh.bin")
        fresh.writeBytes(ByteArray(chunk + 5) { 3 })
        val stored = vault.store(FileSource(fresh))
        val repeated = vault.store(FileSource(fresh))
        assertTrue(!stored.duplicate && repeated.duplicate && stored.entry.file == repeated.entry.file)
        val damaged = stored.entry.file.readBytes()
        damaged[damaged.size - 1] = (damaged[damaged.size - 1].toInt() xor 1).toByte()
        stored.entry.file.writeBytes(damaged)
        assertEquals(Vault.MoveResult.RETAINED, Vault.finishMove(stored) { fail("Corrupt copy") })
        assertTrue(fresh.exists())

        val cancelSource = File(root, "cancel.bin")
        cancelSource.writeBytes(ByteArray(8192) { 88 })
        val cancelImport = vault.store(FileSource(cancelSource))
        val cancelled = Vault.finishMove(cancelImport, check = { throw java.util.concurrent.CancellationException() }) {
            fail("Cancelled")
        }
        assertEquals(Vault.MoveResult.RETAINED, cancelled)
        val replacement = File(root, "replacement.tmp")
        replacement.writeBytes(ByteArray(8192) { 88 })
        Files.move(replacement.toPath(), cancelSource.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE)
        assertEquals(Vault.MoveResult.RETAINED, Vault.finishMove(cancelImport) { fail("Replaced") })

        val big = File(root, "big.bin")
        big.writeBytes(ByteArray(8 * chunk) { 1 })
        var calls = 0
        rejects {
            vault.store(FileSource(big), check = { if (++calls > 3) throw java.util.concurrent.CancellationException() })
        }
        assertTrue(root.listFiles()!!.none { it.name.endsWith(".partial") })
        assertTrue(vault.entries().none { it.name == big.name })
    }

    @Test
    fun unknownSizeSource() {
        val data = ByteArray(chunk * 2 + 7) { (it % 251).toByte() }
        val source = object : ImportSource {
            override val name = "stream.bin"
            override fun open() = data.inputStream()
            override fun version() = FileVersion(-1, 0, "stream")
        }
        val stored = vault.store(source)
        assertEquals(data.size.toLong(), stored.entry.size)
        val target = File(root, "out.bin")
        vault.export(stored.entry, target)
        assertArrayEquals(data, target.readBytes())
        assertEquals(Vault.MoveResult.RETAINED, Vault.finishMove(stored) { fail("Unknown version") })
    }

    @Test
    fun notes() {
        var note = Vault.Note(title = "Moja notatka", text = "Tajna treść 🔐\nDruga linia")
        vault.saveNote(note)
        val noteFile = File(root, note.id.toString().uppercase() + ".s1note")
        val ciphertext = noteFile.readBytes()
        assertFalse(contains(ciphertext, note.title.toByteArray()))
        assertFalse(contains(ciphertext, note.text.toByteArray()))
        assertEquals(listOf(note), vault.notes())
        note = note.copy(text = "Nowa treść")
        vault.saveNote(note)
        assertEquals(listOf(note), vault.notes())
        assertEquals(listOf(noteFile), Vault(root, randomKey()).noteListing().damaged)
        rejects { vault.saveNote(Vault.Note()) }
        val broken = noteFile.readBytes()
        broken[0] = (broken[0].toInt() xor 1).toByte()
        noteFile.writeBytes(broken)
        assertTrue(vault.notes().isEmpty())
        assertEquals(listOf(noteFile), vault.noteListing().damaged)
        vault.deleteNote(note.id)
        assertTrue(vault.notes().isEmpty())
        assertEquals("pierwsza linia", Vault.Note(text = "\n  pierwsza linia\ndruga").label("Untitled"))
        assertEquals("Untitled", Vault.Note(text = "  ").label("Untitled"))
    }

    @Test
    fun damagedItemsAndNames() {
        val good = File(root, "dobry.txt").also { it.writeBytes(byteArrayOf(1, 2, 3)) }
        vault.store(FileSource(good))
        val note = Vault.Note(title = "Notatka")
        vault.saveNote(note)
        val junk = File(root, UUID.randomUUID().toString().uppercase() + ".s1").also { it.writeBytes(ByteArray(100) { 7 }) }
        val empty = File(root, UUID.randomUUID().toString().uppercase() + ".s1").also { it.writeBytes(ByteArray(0)) }
        val folder = File(root, UUID.randomUUID().toString().uppercase() + ".s1").also { it.mkdir() }
        val badNote = File(root, UUID.randomUUID().toString().uppercase() + ".s1note").also { it.writeBytes(ByteArray(64) { 3 }) }
        val hugeNote = File(root, UUID.randomUUID().toString().uppercase() + ".s1note")
        java.io.RandomAccessFile(hugeNote, "rw").use { it.setLength(Vault.MAXIMUM_NOTE_SIZE + 1) }
        val listing = vault.listing()
        assertEquals(listOf(good.name), listing.entries.map { it.name })
        assertEquals(listOf(junk, empty, folder).sortedBy { it.name }, listing.damaged)
        val notes = vault.noteListing()
        assertEquals(listOf(note), notes.notes)
        assertEquals(listOf(badNote, hugeNote).sortedBy { it.name }, notes.damaged)
        rejects { vault.saveNote(Vault.Note(text = "x".repeat(Vault.MAXIMUM_NOTE_SIZE.toInt()))) }
        val other = File(root, "inny.txt").also { it.writeBytes(byteArrayOf(4, 5, 6)) }
        assertFalse(vault.store(FileSource(other)).duplicate)
        rejects { Vault.removeDamaged(root, good) }
        rejects { Vault.removeDamaged(File(root, "inny"), junk) }
        Vault.removeDamaged(root, junk)
        Vault.removeDamaged(root, badNote)
        assertFalse(junk.exists() || badNote.exists())
        assertEquals(2, vault.entries().size)

        assertEquals("fakturafdp.exe", Vault.safeName("faktura\u202Efdp.exe"))
        assertEquals("a_b_c", Vault.safeName("a/b\u0000c"))
        assertEquals("file", Vault.safeName(" \u200B "))
        assertEquals("file", Vault.safeName(".."))
        assertEquals("zażółć.txt", Vault.safeName("  zażółć.txt "))
        val long = Vault.safeName("ż".repeat(300) + ".pdf")
        assertTrue(long.toByteArray().size <= Vault.MAXIMUM_NAME_BYTES)
        assertTrue(long.endsWith(".pdf") && long.startsWith("żż"))
        Vault.syncFolder(root)
    }

    @Test
    fun vaultCode() {
        val key = randomKey()
        val box = Storage.sealInner(key, SecretKind.PIN, "123456".toCharArray())
        assertEquals(60, box.box.size)
        assertArrayEquals(key, Storage.openInner(box, "123456".toCharArray()))
        try {
            Storage.openInner(box, "123457".toCharArray())
            fail("Expected wrong code")
        } catch (error: WrongSecret) {
        }
        try {
            Storage.openInner(box.copy(kind = SecretKind.PASSWORD), "123456".toCharArray())
            fail("Expected wrong code")
        } catch (error: WrongSecret) {
        }
        val opened = Vault(root, key)
        assertTrue(Storage.verify(box, "123456".toCharArray(), opened))
        assertFalse(Storage.verify(box, "000000".toCharArray(), opened))
        assertFalse(Storage.verify(box, "123456".toCharArray(), Vault(root, randomKey())))
    }

    @Test
    fun readsFilesWrittenByIos() {
        val fixture = File(javaClass.classLoader!!.getResource("ios")!!.toURI())
        fixture.listFiles()!!.forEach { it.copyTo(File(root, it.name)) }
        val ios = Vault(root, ByteArray(32) { it.toByte() })
        val entry = ios.entries().single()
        assertEquals("zażółć gęślą.txt", java.text.Normalizer.normalize(entry.name, java.text.Normalizer.Form.NFC))
        val target = File(root, "out.txt")
        ios.export(entry, target)
        assertArrayEquals(ByteArray(4099) { ((it * 7 + 3) % 251).toByte() }, target.readBytes())
        val note = ios.notes().single()
        assertEquals(UUID.fromString("6F1C2A52-8A4D-4C1B-9E07-3C5D2B1A0F11"), note.id)
        assertEquals("Moja notatka", note.title)
        assertEquals("Tajna treść 🔐\nDruga linia", note.text)
        assertEquals(1766145600250L, note.modified)
        val copy = File(root, entry.name).also { target.copyTo(it) }
        assertTrue(ios.store(FileSource(copy)).duplicate)
        val renamed = File(root, "zażółć gęślą.txt").also { it.writeBytes(byteArrayOf(1, 2, 3)) }
        try {
            ios.store(FileSource(renamed))
            fail("Expected name conflict")
        } catch (error: VaultException) {
            assertEquals(VaultException.Kind.NAME_CONFLICT, error.kind)
        }
    }
}
