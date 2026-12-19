import CryptoKit
import Foundation

struct Vault {
    enum Failure: Error { case invalid, oversized }
    let folder: URL
    let key: SymmetricKey
    static let limit = 25 * 1024 * 1024

    struct Entry: Identifiable {
        let id: URL
        let name: String
    }

    private func header(_ file: FileHandle) throws -> Data {
        guard let size = try file.read(upToCount: 2), size.count == 2 else { throw Failure.invalid }
        let length = Int(size[0]) * 256 + Int(size[1])
        guard (29...2048).contains(length),
              let data = try file.read(upToCount: length), data.count == length else { throw Failure.invalid }
        return data
    }

    func entries() throws -> [Entry] {
        try FileManager.default.contentsOfDirectory(at: folder, includingPropertiesForKeys: nil)
            .filter { $0.pathExtension == "s1" }
            .map { url in
                let file = try FileHandle(forReadingFrom: url)
                defer { try? file.close() }
                let bytes = try AES.GCM.open(AES.GCM.SealedBox(combined: header(file)), using: key,
                                             authenticating: Data(url.lastPathComponent.utf8))
                guard let name = String(data: bytes, encoding: .utf8) else { throw Failure.invalid }
                return Entry(id: url, name: name)
            }.sorted { $0.name.localizedStandardCompare($1.name) == .orderedAscending }
    }

    func store(_ source: URL) throws {
        let file = try FileHandle(forReadingFrom: source)
        defer { try? file.close() }
        let size = try file.seekToEnd()
        guard size <= Self.limit else { throw Failure.oversized }
        try file.seek(toOffset: 0)
        let data = try file.read(upToCount: Self.limit + 1) ?? Data()
        guard data.count == size else { throw Failure.invalid }
        let url = folder.appendingPathComponent(UUID().uuidString + ".s1")
        guard let name = try AES.GCM.seal(Data(source.lastPathComponent.utf8), using: key,
                                          authenticating: Data(url.lastPathComponent.utf8)).combined,
              name.count <= 2048,
              let body = try AES.GCM.seal(data, using: key, authenticating: name).combined
        else { throw Failure.invalid }
        var record = Data([UInt8(name.count / 256), UInt8(name.count % 256)])
        record.append(name)
        record.append(body)
        try record.write(to: url, options: [.atomic, .completeFileProtection])
        do {
            guard try read(url) == data else { throw Failure.invalid }
        } catch {
            try? FileManager.default.removeItem(at: url)
            throw error
        }
    }

    func read(_ url: URL) throws -> Data {
        let file = try FileHandle(forReadingFrom: url)
        defer { try? file.close() }
        let name = try header(file)
        _ = try AES.GCM.open(AES.GCM.SealedBox(combined: name), using: key,
                             authenticating: Data(url.lastPathComponent.utf8))
        guard let data = try file.read(upToCount: Self.limit + 29), data.count <= Self.limit + 28
        else { throw Failure.invalid }
        return try AES.GCM.open(AES.GCM.SealedBox(combined: data), using: key, authenticating: name)
    }
}
