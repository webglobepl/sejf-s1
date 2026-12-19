import CommonCrypto
import CryptoKit
import Foundation

enum SecretKind: UInt8, Sendable {
    case pin = 0
    case password = 1

    func accepts(_ text: String) -> Bool {
        switch self {
        case .pin: return (6...32).contains(text.count) && text.allSatisfy { ("0"..."9").contains($0) }
        case .password: return (8...256).contains(text.count)
        }
    }
}

struct WrongSecret: Error {}

struct SecretBox: Sendable {
    static let magic = Data("S1P1".utf8)
    static let iterations: UInt32 = 600_000
    static let headerSize = 4 + 1 + 4 + 16
    static let size = headerSize + 12 + 32 + 16

    let kind: SecretKind
    let iterations: UInt32
    let salt: Data
    let box: Data

    var header: Data {
        Self.magic + Data([kind.rawValue]) + withUnsafeBytes(of: iterations.bigEndian) { Data($0) } + salt
    }

    var data: Data { header + box }

    init(kind: SecretKind, iterations: UInt32, salt: Data, box: Data) {
        self.kind = kind
        self.iterations = iterations
        self.salt = salt
        self.box = box
    }

    init?(data: Data) {
        let bytes = [UInt8](data)
        guard bytes.count == Self.size, Data(bytes[0..<4]) == Self.magic,
              let kind = SecretKind(rawValue: bytes[4]) else { return nil }
        let iterations = bytes[5..<9].reduce(UInt32(0)) { ($0 << 8) | UInt32($1) }
        guard (100_000...10_000_000).contains(iterations) else { return nil }
        self.init(kind: kind, iterations: iterations, salt: Data(bytes[9..<Self.headerSize]),
                  box: Data(bytes[Self.headerSize...]))
    }

    private static func derive(_ secret: String, salt: Data, iterations: UInt32) throws -> SymmetricKey {
        var derived = [UInt8](repeating: 0, count: 32)
        defer { derived.withUnsafeMutableBytes { _ = memset_s($0.baseAddress, $0.count, 0, $0.count) } }
        let password = Array(secret.utf8)
        let status = salt.withUnsafeBytes { saltBytes in
            CCKeyDerivationPBKDF(CCPBKDFAlgorithm(kCCPBKDF2), password.map { CChar(bitPattern: $0) }, password.count,
                                 saltBytes.bindMemory(to: UInt8.self).baseAddress, salt.count,
                                 CCPseudoRandomAlgorithm(kCCPRFHmacAlgSHA256), iterations, &derived, derived.count)
        }
        guard status == kCCSuccess else { throw Vault.Failure.invalid }
        return SymmetricKey(data: derived)
    }

    static func seal(_ key: SymmetricKey, kind: SecretKind, secret: String) throws -> SecretBox {
        var salt = Data(count: 16)
        let status = salt.withUnsafeMutableBytes { SecRandomCopyBytes(kSecRandomDefault, 16, $0.baseAddress!) }
        guard status == errSecSuccess else { throw Vault.Failure.invalid }
        let empty = SecretBox(kind: kind, iterations: iterations, salt: salt, box: Data())
        let wrapping = try derive(secret, salt: salt, iterations: iterations)
        let raw = key.withUnsafeBytes { Data($0) }
        guard let box = try AES.GCM.seal(raw, using: wrapping, authenticating: empty.header).combined else {
            throw Vault.Failure.invalid
        }
        return SecretBox(kind: kind, iterations: iterations, salt: salt, box: box)
    }

    func open(_ secret: String) throws -> SymmetricKey {
        let wrapping = try Self.derive(secret, salt: salt, iterations: iterations)
        do {
            let raw = try AES.GCM.open(AES.GCM.SealedBox(combined: box), using: wrapping, authenticating: header)
            guard raw.count == 32 else { throw Vault.Failure.invalid }
            return SymmetricKey(data: raw)
        } catch {
            throw WrongSecret()
        }
    }
}
