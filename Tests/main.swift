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
        rejects { _ = try Vault(folder: root, key: SymmetricKey(size: .bits256)).entries() }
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
