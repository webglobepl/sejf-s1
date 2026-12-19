import Foundation
import CryptoKit

func rejects(_ action: () throws -> Void) {
    do { try action(); fatalError("Expected failure") } catch {}
}

let root = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
try FileManager.default.createDirectory(at: root, withIntermediateDirectories: true)
defer { try? FileManager.default.removeItem(at: root) }
let vault = Vault(folder: root, key: SymmetricKey(size: .bits256))
let source = root.appendingPathComponent("zażółć.txt")
for data in [Data(), Data("prywatny dokument".utf8), Data(repeating: 42, count: Vault.limit)] {
    try data.write(to: source)
    try vault.store(source)
    let list = try vault.entries()
    precondition(list.count == 1 && list[0].name == source.lastPathComponent)
    let url = list[0].id
    let output = try vault.read(url)
    precondition(output == data)
    var bytes = try Data(contentsOf: url)
    precondition(bytes.range(of: Data(source.lastPathComponent.utf8)) == nil)
    rejects { _ = try Vault(folder: root, key: SymmetricKey(size: .bits256)).entries() }
    bytes[bytes.count - 1] ^= 1
    try bytes.write(to: url)
    rejects { _ = try vault.read(url) }
    try bytes.prefix(1).write(to: url)
    rejects { _ = try vault.entries() }
    try FileManager.default.removeItem(at: url)
}
try Data(repeating: 1, count: Vault.limit + 1).write(to: source)
rejects { try vault.store(source) }
print("OK")
