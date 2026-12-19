import CryptoKit
import Foundation

struct Vault: Sendable {
    enum Failure: Error { case invalid }
    let folder: URL
    let key: SymmetricKey
    static let chunkSize = 1024 * 1024
    private static let maximumLegacyBoxSize: UInt64 = 25 * 1024 * 1024 + 28
    private static let marker = Data([0xff, 0xff])

    struct Entry: Identifiable, Sendable {
        let id: URL
        let name: String
    }

    private struct Header {
        let name: String
        let sealedName: Data
        let size: UInt64?
    }

    private func number(_ value: UInt64) -> Data {
        withUnsafeBytes(of: value.bigEndian) { Data($0) }
    }

    private func exact(_ file: FileHandle, _ count: Int) throws -> Data {
        var bytes = Data()
        while bytes.count < count {
            try Task.checkCancellation()
            guard let part = try file.read(upToCount: count - bytes.count), !part.isEmpty else {
                throw Failure.invalid
            }
            bytes.append(part)
        }
        return bytes
    }

    private func header(_ file: FileHandle, id: URL) throws -> Header {
        var length = try exact(file, 2)
        var context = Data(id.lastPathComponent.utf8)
        var size: UInt64?
        if length == Self.marker {
            let bytes = try exact(file, 8)
            size = bytes.reduce(UInt64(0)) { ($0 << 8) | UInt64($1) }
            context.append(Self.marker)
            context.append(bytes)
            length = try exact(file, 2)
        }
        let count = Int(length[0]) * 256 + Int(length[1])
        guard (29...2048).contains(count) else { throw Failure.invalid }
        let sealed = try exact(file, count)
        let bytes = try AES.GCM.open(AES.GCM.SealedBox(combined: sealed), using: key, authenticating: context)
        guard let name = String(data: bytes, encoding: .utf8), !name.isEmpty,
              name != ".", name != "..", !name.contains("/") else { throw Failure.invalid }
        return Header(name: name, sealedName: sealed, size: size)
    }

    static func discardInterruptedImports(in folder: URL) {
        let manager = FileManager.default
        guard let files = try? manager.contentsOfDirectory(at: folder, includingPropertiesForKeys: nil) else { return }
        for file in files where file.lastPathComponent.hasSuffix(".s1.partial") {
            let stem = file.deletingPathExtension().deletingPathExtension().lastPathComponent
            if UUID(uuidString: stem) != nil { try? manager.removeItem(at: file) }
        }
    }

    func entries() throws -> [Entry] {
        try FileManager.default.contentsOfDirectory(at: folder, includingPropertiesForKeys: nil)
            .filter { $0.pathExtension == "s1" }
            .map { url in
                let file = try FileHandle(forReadingFrom: url)
                defer { try? file.close() }
                return Entry(id: url, name: try header(file, id: url).name)
            }.sorted { $0.name.localizedStandardCompare($1.name) == .orderedAscending }
    }

    private func chunks(_ size: UInt64, action: (UInt64, Int) throws -> Void) throws {
        var offset: UInt64 = 0
        while offset < size {
            try Task.checkCancellation()
            let count = min(UInt64(Self.chunkSize), size - offset)
            try autoreleasepool { try action(offset, Int(count)) }
            offset += count
        }
    }

    private func decrypt(_ url: URL, id: URL, consume: (Data) throws -> Void) throws {
        let file = try FileHandle(forReadingFrom: url)
        defer { try? file.close() }
        let info = try header(file, id: id)
        if let size = info.size {
            try chunks(size) { offset, count in
                let box = try AES.GCM.SealedBox(combined: exact(file, count + 28))
                try consume(AES.GCM.open(box, using: key, authenticating: info.sealedName + number(offset)))
            }
        } else {
            let start = try file.offset()
            let end = try file.seekToEnd()
            guard end >= start, end - start <= Self.maximumLegacyBoxSize else { throw Failure.invalid }
            try file.seek(toOffset: start)
            let box = try AES.GCM.SealedBox(combined: exact(file, Int(end - start)))
            try consume(AES.GCM.open(box, using: key, authenticating: info.sealedName))
        }
        guard (try file.read(upToCount: 1) ?? Data()).isEmpty else { throw Failure.invalid }
    }

    func store(_ source: URL, progress: (Double) -> Void = { _ in }) throws {
        let input = try FileHandle(forReadingFrom: source)
        defer { try? input.close() }
        let size = try input.seekToEnd()
        try input.seek(toOffset: 0)
        let url = folder.appendingPathComponent(UUID().uuidString + ".s1")
        let temporary = url.appendingPathExtension("partial")
        let prefix = Self.marker + number(size)
        guard let name = try AES.GCM.seal(Data(source.lastPathComponent.utf8), using: key,
                                          authenticating: Data(url.lastPathComponent.utf8) + prefix).combined,
              name.count <= 2048 else { throw Failure.invalid }
        let length = Data([UInt8(name.count / 256), UInt8(name.count % 256)])
        try (prefix + length + name).write(to: temporary, options: [.withoutOverwriting, .completeFileProtection])
        defer { try? FileManager.default.removeItem(at: temporary) }
        let output = try FileHandle(forWritingTo: temporary)
        defer { try? output.close() }
        try output.seekToEnd()
        try chunks(size) { offset, count in
            let data = try exact(input, count)
            guard let block = try AES.GCM.seal(data, using: key, authenticating: name + number(offset)).combined
            else { throw Failure.invalid }
            try output.write(contentsOf: block)
            progress(0.5 * Double(offset + UInt64(count)) / Double(size))
        }
        try output.synchronize()
        try output.close()
        try input.seek(toOffset: 0)
        var verified: UInt64 = 0
        try decrypt(temporary, id: url) { data in
            guard try exact(input, data.count) == data else { throw Failure.invalid }
            verified += UInt64(data.count)
            progress(0.5 + 0.5 * Double(verified) / Double(size))
        }
        guard verified == size, try input.seekToEnd() == size else { throw Failure.invalid }
        try Task.checkCancellation()
        try FileManager.default.moveItem(at: temporary, to: url)
    }

    func export(_ entry: Entry, to target: URL) throws {
        try Data().write(to: target, options: [.withoutOverwriting, .completeFileProtection])
        do {
            let output = try FileHandle(forWritingTo: target)
            defer { try? output.close() }
            try decrypt(entry.id, id: entry.id) { try output.write(contentsOf: $0) }
            try Task.checkCancellation()
            try output.close()
        } catch {
            try? FileManager.default.removeItem(at: target)
            throw error
        }
    }
}
