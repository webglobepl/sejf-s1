import CryptoKit
import Darwin
import Foundation

struct Vault: Sendable {
    enum Failure: Error { case invalid, nameConflict }
    let folder: URL
    let key: SymmetricKey
    static let chunkSize = 1024 * 1024
    private static let maximumLegacyBoxSize: UInt64 = 25 * 1024 * 1024 + 28
    private static let marker = Data([0xff, 0xff])

    struct Entry: Identifiable, Sendable {
        let id: URL
        let name: String
        let size: UInt64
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
        for file in files where file.lastPathComponent.hasSuffix(".s1.partial") || file.lastPathComponent.hasSuffix(".s1note.partial") {
            let stem = file.deletingPathExtension().deletingPathExtension().lastPathComponent
            if UUID(uuidString: stem) != nil { try? manager.removeItem(at: file) }
        }
    }

    struct Listing: Sendable {
        let entries: [Entry]
        let damaged: [URL]
    }

    private func entry(_ url: URL) throws -> Entry {
        let file = try FileHandle(forReadingFrom: url)
        defer { try? file.close() }
        let info = try header(file, id: url)
        if let size = info.size { return Entry(id: url, name: info.name, size: size) }
        let start = try file.offset()
        let end = try file.seekToEnd()
        guard end >= start + 28 else { throw Failure.invalid }
        return Entry(id: url, name: info.name, size: end - start - 28)
    }

    func listing() throws -> Listing {
        var entries: [Entry] = []
        var damaged: [URL] = []
        for url in try FileManager.default.contentsOfDirectory(at: folder, includingPropertiesForKeys: nil)
        where url.pathExtension == "s1" {
            do {
                entries.append(try entry(url))
            } catch is CancellationError {
                throw CancellationError()
            } catch {
                damaged.append(url)
            }
        }
        return Listing(entries: entries.sorted { $0.name.localizedStandardCompare($1.name) == .orderedAscending },
                       damaged: damaged.sorted { $0.lastPathComponent < $1.lastPathComponent })
    }

    func entries() throws -> [Entry] {
        try listing().entries
    }

    static func removeDamaged(_ url: URL, in folder: URL) throws {
        guard url.deletingLastPathComponent().standardizedFileURL == folder.standardizedFileURL,
              ["s1", "s1note"].contains(url.pathExtension) else { throw Failure.invalid }
        try FileManager.default.removeItem(at: url)
        try sync(folder)
    }

    static func sync(_ url: URL) throws {
        let descriptor = open(url.path, O_RDONLY)
        guard descriptor >= 0 else { throw Failure.invalid }
        defer { close(descriptor) }
        if fcntl(descriptor, F_FULLFSYNC) != 0 {
            guard fsync(descriptor) == 0 else { throw Failure.invalid }
        }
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

    fileprivate struct Version: Equatable, Sendable {
        let device: dev_t
        let inode: ino_t
        let size: off_t
        let modified: timespec

        init(_ url: URL) throws {
            var info = stat()
            guard lstat(url.path, &info) == 0, info.st_mode & S_IFMT == S_IFREG,
                  info.st_size >= 0 else { throw Failure.invalid }
            device = info.st_dev
            inode = info.st_ino
            size = info.st_size
            modified = info.st_mtimespec
        }

        static func == (lhs: Self, rhs: Self) -> Bool {
            lhs.device == rhs.device && lhs.inode == rhs.inode && lhs.size == rhs.size &&
            lhs.modified.tv_sec == rhs.modified.tv_sec && lhs.modified.tv_nsec == rhs.modified.tv_nsec
        }
    }

    struct ImportResult: Sendable {
        let entry: Entry
        let duplicate: Bool
        fileprivate let source: URL
        fileprivate let original: Version
        fileprivate let encrypted: Version
    }

    @discardableResult
    func store(_ source: URL, progress: (Double) -> Void = { _ in }) throws -> ImportResult {
        try Task.checkCancellation()
        let list = try entries()
        let original = try Version(source)
        for candidate in list where candidate.size == UInt64(original.size) {
            try Task.checkCancellation()
            let encrypted = try Version(candidate.id)
            if try matches(source, entry: candidate) {
                guard try Version(source) == original, try Version(candidate.id) == encrypted else {
                    throw Failure.invalid
                }
                return ImportResult(entry: candidate, duplicate: true, source: source,
                                    original: original, encrypted: encrypted)
            }
        }
        guard !list.contains(where: { $0.name.localizedCaseInsensitiveCompare(source.lastPathComponent) == .orderedSame })
        else { throw Failure.nameConflict }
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
        if fcntl(output.fileDescriptor, F_FULLFSYNC) != 0 { try output.synchronize() }
        try output.close()
        try input.seek(toOffset: 0)
        var verified: UInt64 = 0
        try decrypt(temporary, id: url) { data in
            guard try exact(input, data.count) == data else { throw Failure.invalid }
            verified += UInt64(data.count)
            progress(0.5 + 0.5 * Double(verified) / Double(size))
        }
        guard verified == size, try input.seekToEnd() == size, try Version(source) == original else { throw Failure.invalid }
        try Task.checkCancellation()
        try FileManager.default.moveItem(at: temporary, to: url)
        try Self.sync(folder)
        return ImportResult(entry: Entry(id: url, name: source.lastPathComponent, size: size), duplicate: false,
                            source: source, original: original, encrypted: try Version(url))
    }

    enum MoveResult: Equatable, Sendable { case moved, retained, failed(String) }

    private enum Comparison: Error { case different }

    private func matches(_ source: URL, entry: Entry) throws -> Bool {
        let file = try FileHandle(forReadingFrom: source)
        defer { try? file.close() }
        guard try file.seekToEnd() == entry.size else { return false }
        try file.seek(toOffset: 0)
        do {
            try decrypt(entry.id, id: entry.id) { data in
                try Task.checkCancellation()
                guard try exact(file, data.count) == data else { throw Comparison.different }
            }
            return try file.offset() == entry.size
        } catch Comparison.different {
            return false
        }
    }

    static func finishMove(_ stored: ImportResult, trash: (URL) throws -> Void) -> MoveResult {
        do {
            try Task.checkCancellation()
            guard try Version(stored.entry.id) == stored.encrypted,
                  try Version(stored.source) == stored.original else { return .retained }
            try Task.checkCancellation()
            try trash(stored.source)
            return .moved
        } catch is CancellationError {
            return .retained
        } catch {
            return .failed(error.localizedDescription)
        }
    }

    static func trashOriginal(_ stored: ImportResult) -> MoveResult {
        finishMove(stored) { url in
            var coordination: NSError?
            var failure: Error?
            NSFileCoordinator().coordinate(writingItemAt: url, options: .forDeleting, error: &coordination) { target in
                do {
                    try FileManager.default.trashItem(at: target, resultingItemURL: nil)
                } catch {
                    failure = error
                }
            }
            if let error = coordination ?? failure { throw error }
        }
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

extension Vault {
    struct Note: Codable, Identifiable, Equatable, Sendable {
        var id = UUID()
        var title = ""
        var text = ""
        var modified = Date()

        var isEmpty: Bool {
            title.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty &&
            text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
        }

        var label: String {
            let name = title.trimmingCharacters(in: .whitespacesAndNewlines)
            if !name.isEmpty { return name }
            let first = text.trimmingCharacters(in: .whitespacesAndNewlines).prefix { !$0.isNewline }
            return first.isEmpty ? String(localized: "Untitled") : String(first.prefix(80))
        }
    }

    private func noteURL(_ id: UUID) -> URL {
        folder.appendingPathComponent(id.uuidString + ".s1note")
    }

    static let maximumNoteSize = 16 * 1024 * 1024

    struct NoteListing: Sendable {
        let notes: [Note]
        let damaged: [URL]
    }

    func saveNote(_ note: Note) throws {
        guard !note.isEmpty else { throw Failure.invalid }
        let url = noteURL(note.id)
        let bytes = try JSONEncoder().encode(note)
        let box = try AES.GCM.seal(bytes, using: key, authenticating: Data(url.lastPathComponent.utf8))
        guard let encrypted = box.combined, encrypted.count <= Self.maximumNoteSize else { throw Failure.invalid }
        let temporary = url.appendingPathExtension("partial")
        try? FileManager.default.removeItem(at: temporary)
        defer { try? FileManager.default.removeItem(at: temporary) }
        try encrypted.write(to: temporary, options: [.withoutOverwriting, .completeFileProtection])
        try Self.sync(temporary)
        guard rename(temporary.path, url.path) == 0 else { throw Failure.invalid }
        try Self.sync(folder)
    }

    private func note(_ url: URL) throws -> Note {
        let size = try url.resourceValues(forKeys: [.fileSizeKey, .isRegularFileKey])
        guard size.isRegularFile == true, let count = size.fileSize, count <= Self.maximumNoteSize else { throw Failure.invalid }
        let box = try AES.GCM.SealedBox(combined: Data(contentsOf: url))
        let bytes = try AES.GCM.open(box, using: key, authenticating: Data(url.lastPathComponent.utf8))
        let note = try JSONDecoder().decode(Note.self, from: bytes)
        guard noteURL(note.id).lastPathComponent == url.lastPathComponent else { throw Failure.invalid }
        return note
    }

    func noteListing() throws -> NoteListing {
        var notes: [Note] = []
        var damaged: [URL] = []
        for url in try FileManager.default.contentsOfDirectory(at: folder, includingPropertiesForKeys: nil)
        where url.pathExtension == "s1note" {
            do { notes.append(try note(url)) } catch { damaged.append(url) }
        }
        return NoteListing(notes: notes.sorted { $0.modified > $1.modified },
                           damaged: damaged.sorted { $0.lastPathComponent < $1.lastPathComponent })
    }

    func notes() throws -> [Note] {
        try noteListing().notes
    }

    func deleteNote(_ id: UUID) throws {
        try FileManager.default.removeItem(at: noteURL(id))
        try Self.sync(folder)
    }
}
