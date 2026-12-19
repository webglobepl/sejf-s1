import Foundation
import CryptoKit

func rejects(_ action: () throws -> Void) {
    do { try action(); fatalError("Expected failure") } catch {}
}

let manager = FileManager.default
let root = manager.temporaryDirectory.appendingPathComponent(UUID().uuidString)
try manager.createDirectory(at: root, withIntermediateDirectories: true)
defer { try? manager.removeItem(at: root) }
let vault = Vault(folder: root, key: SymmetricKey(size: .bits256))
let source = root.appendingPathComponent("zażółć.txt")
let target = root.appendingPathComponent("test.out")
let chunk = Vault.chunkSize

for size in [0, 1, chunk - 1, chunk, chunk + 1, 25 * chunk, 25 * chunk + 1, 64 * chunk + 19] {
    try autoreleasepool {
        let data = Data(repeating: 42, count: size)
        try data.write(to: source)
        try vault.store(source)
        let list = try vault.entries()
        precondition(list.count == 1 && list[0].name == source.lastPathComponent)
        let entry = list[0]
        try vault.export(entry, to: target)
        let restored = try Data(contentsOf: target)
        precondition(restored == data)
        rejects { try vault.export(entry, to: target) }
        try manager.removeItem(at: target)
        let foreign = try Vault(folder: root, key: SymmetricKey(size: .bits256)).listing()
        precondition(foreign.entries.isEmpty && foreign.damaged == [entry.id])
        var bytes = try Data(contentsOf: entry.id)
        precondition(bytes.range(of: Data(entry.name.utf8)) == nil)
        func damaged(_ record: Data) throws {
            try record.write(to: entry.id)
            rejects { try vault.export(entry, to: target) }
            precondition(!manager.fileExists(atPath: target.path))
        }
        try damaged(bytes.dropLast())
        try damaged(bytes + Data([1]))
        if size == 25 * chunk {
            let start = 12 + Int(bytes[10]) * 256 + Int(bytes[11])
            let block = chunk + 28
            let swapped = bytes.prefix(start) + bytes[start+block..<start+2*block]
                + bytes[start..<start+block] + bytes.dropFirst(start+2*block)
            try damaged(swapped)
            try damaged(bytes.dropLast(block))
        }
        bytes[bytes.count - 1] ^= 1
        try damaged(bytes)
        bytes[9] ^= 1
        try damaged(bytes)
        try manager.removeItem(at: entry.id)
        print("OK", size)
    }
}

let oldURL = root.appendingPathComponent("legacy.s1")
let original = Data("prywatny dokument".utf8)
let name = try AES.GCM.seal(Data(source.lastPathComponent.utf8), using: vault.key,
                            authenticating: Data(oldURL.lastPathComponent.utf8)).combined!
let body = try AES.GCM.seal(original, using: vault.key, authenticating: name).combined!
try (Data([0, UInt8(name.count)]) + name + body).write(to: oldURL)
let old = try vault.entries()[0]
try vault.export(old, to: target)
let restored = try Data(contentsOf: target)
precondition(restored == original)
print("OK legacy")

let partial = root.appendingPathComponent(UUID().uuidString + ".s1.partial")
try Data().write(to: partial)
Vault.discardInterruptedImports(in: root)
precondition(!manager.fileExists(atPath: partial.path) && manager.fileExists(atPath: oldURL.path))
print("OK cleanup")

try original.write(to: source)
let duplicate = try vault.store(source)
precondition(duplicate.duplicate && duplicate.entry.id == old.id)
let renamed = root.appendingPathComponent("inna-nazwa.txt")
try original.write(to: renamed)
let same = try vault.store(renamed)
precondition(same.duplicate && same.entry.id == old.id)
var changed = original
changed[0] ^= 1
try changed.write(to: source)
do {
    try vault.store(source)
    fatalError("Expected name conflict")
} catch Vault.Failure.nameConflict {}
let unchangedCount = try vault.entries().count
precondition(unchangedCount == 1)
let retained = Vault.finishMove(duplicate) { _ in fatalError("Changed file") }
precondition(retained == .retained)
let denied = Vault.finishMove(same) { _ in throw CocoaError(.fileWriteNoPermission) }
precondition(denied != .retained && denied != .moved && manager.fileExists(atPath: renamed.path))
let bin = root.appendingPathComponent("test-bin")
let moved = Vault.finishMove(same) { try manager.moveItem(at: $0, to: bin) }
precondition(moved == .moved && !manager.fileExists(atPath: renamed.path))
let movedData = try Data(contentsOf: bin)
precondition(movedData == original)
print("OK duplicate, rename, name conflict, changed file, denied, simulated trash")

let fresh = root.appendingPathComponent("fresh.bin")
try Data(repeating: 3, count: chunk + 5).write(to: fresh)
let stored = try vault.store(fresh)
let repeated = try vault.store(fresh)
precondition(!stored.duplicate && repeated.duplicate && stored.entry.id.resolvingSymlinksInPath() == repeated.entry.id.resolvingSymlinksInPath())
var damaged = try Data(contentsOf: stored.entry.id)
damaged[damaged.count - 1] ^= 1
try damaged.write(to: stored.entry.id)
let protected = Vault.finishMove(stored) { _ in fatalError("Corrupt copy") }
precondition(protected == .retained && manager.fileExists(atPath: fresh.path))
print("OK repeated import and corrupted copy")

let cancelSource = root.appendingPathComponent("cancel.bin")
try Data(repeating: 88, count: 8192).write(to: cancelSource)
let cancelImport = try vault.store(cancelSource)
let semaphore = DispatchSemaphore(value: 0)
Task.detached {
    withUnsafeCurrentTask { $0?.cancel() }
    let status = Vault.finishMove(cancelImport) { _ in fatalError("Cancelled") }
    precondition(status == .retained)
    semaphore.signal()
}
precondition(semaphore.wait(timeout: .now() + 5) == .success)
try Data(repeating: 88, count: 8192).write(to: cancelSource, options: .atomic)
let replaced = Vault.finishMove(cancelImport) { _ in fatalError("Replaced") }
precondition(replaced == .retained)
print("OK cancelled move and replaced source")

var note = Vault.Note(title: "Moja notatka", text: "Tajna treść 🔐\nDruga linia")
try vault.saveNote(note)
let noteFile = root.appendingPathComponent(note.id.uuidString + ".s1note")
let ciphertext = try Data(contentsOf: noteFile)
precondition(ciphertext.range(of: Data(note.title.utf8)) == nil)
precondition(ciphertext.range(of: Data(note.text.utf8)) == nil)
let roundTrip = try vault.notes()
precondition(roundTrip == [note])
note.text = "Nowa treść"
try vault.saveNote(note)
let edited = try vault.notes()
precondition(edited == [note])
let check1 = try Vault(folder: root, key: SymmetricKey(size: .bits256)).noteListing().damaged.map(\.lastPathComponent) == [noteFile.lastPathComponent]
precondition(check1)
rejects { try vault.saveNote(Vault.Note()) }
var broken = try Data(contentsOf: noteFile)
broken[0] ^= 1
try broken.write(to: noteFile)
let check2 = try vault.notes().isEmpty && vault.noteListing().damaged.map(\.lastPathComponent) == [noteFile.lastPathComponent]
precondition(check2)
try vault.deleteNote(note.id)
let remaining = try vault.notes()
precondition(remaining.isEmpty && manager.fileExists(atPath: oldURL.path))
print("OK encrypted note, edit, wrong key, corruption, delete")

do {
    let key = SymmetricKey(size: .bits256)
    let box = try SecretBox.seal(key, kind: .pin, secret: "123456")
    precondition(box.data.count == SecretBox.size)
    let parsed = SecretBox(data: box.data)!
    precondition(parsed.kind == .pin && parsed.iterations == SecretBox.iterations)
    let check3 = try parsed.open("123456").withUnsafeBytes { Data($0) } == key.withUnsafeBytes { Data($0) }
    precondition(check3)
    do { _ = try parsed.open("123457"); fatalError("Expected wrong secret") } catch is WrongSecret {}
    let changed = SecretBox(kind: .password, iterations: parsed.iterations, salt: parsed.salt, box: parsed.box)
    do { _ = try changed.open("123456"); fatalError("Expected wrong secret") } catch is WrongSecret {}
    precondition(SecretBox(data: box.data.dropLast()) == nil)
    precondition(SecretKind.pin.accepts("123456") && !SecretKind.pin.accepts("12345") && !SecretKind.pin.accepts("12345a"))
    precondition(SecretKind.password.accepts("abcdefgh") && !SecretKind.password.accepts("abcdefg"))
}

do {
    let folder = root.appendingPathComponent("damaged")
    try manager.createDirectory(at: folder, withIntermediateDirectories: true)
    let damagedVault = Vault(folder: folder, key: SymmetricKey(size: .bits256))
    let good = root.appendingPathComponent("dobry.txt")
    try Data([1, 2, 3]).write(to: good)
    try damagedVault.store(good)
    let note = Vault.Note(title: "Notatka")
    try damagedVault.saveNote(note)
    let junk = folder.appendingPathComponent(UUID().uuidString + ".s1")
    try Data(repeating: 7, count: 100).write(to: junk)
    let empty = folder.appendingPathComponent(UUID().uuidString + ".s1")
    try Data().write(to: empty)
    let directory = folder.appendingPathComponent(UUID().uuidString + ".s1")
    try manager.createDirectory(at: directory, withIntermediateDirectories: true)
    let badNote = folder.appendingPathComponent(UUID().uuidString + ".s1note")
    try Data(repeating: 3, count: 64).write(to: badNote)
    let hugeNote = folder.appendingPathComponent(UUID().uuidString + ".s1note")
    manager.createFile(atPath: hugeNote.path, contents: nil)
    let handle = try FileHandle(forWritingTo: hugeNote)
    try handle.truncate(atOffset: UInt64(Vault.maximumNoteSize + 1))
    try handle.close()
    let listing = try damagedVault.listing()
    precondition(listing.entries.map(\.name) == ["dobry.txt"])
    precondition(Set(listing.damaged.map(\.lastPathComponent)) == Set([junk, empty, directory].map(\.lastPathComponent)))
    let notes = try damagedVault.noteListing()
    precondition(notes.notes == [note])
    precondition(Set(notes.damaged.map(\.lastPathComponent)) == Set([badNote, hugeNote].map(\.lastPathComponent)))
    rejects { try damagedVault.saveNote(Vault.Note(text: String(repeating: "x", count: Vault.maximumNoteSize))) }
    let other = root.appendingPathComponent("inny.txt")
    try Data([4, 5, 6]).write(to: other)
    let check4 = try !damagedVault.store(other).duplicate
    precondition(check4)
    rejects { try Vault.removeDamaged(good, in: folder) }
    try Vault.removeDamaged(junk, in: folder)
    try Vault.removeDamaged(badNote, in: folder)
    precondition(!manager.fileExists(atPath: junk.path) && !manager.fileExists(atPath: badNote.path))
    let check5 = try damagedVault.entries().count == 2
    precondition(check5)
    let partial = folder.appendingPathComponent(UUID().uuidString + ".s1note.partial")
    try Data().write(to: partial)
    Vault.discardInterruptedImports(in: folder)
    precondition(!manager.fileExists(atPath: partial.path))
}
print("Secret and damaged item tests passed")
