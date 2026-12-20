import CryptoKit
import Foundation
import LocalAuthentication
import Security

enum UnlockFailure: Error { case keyLost }

enum UnlockResult {
    case opened(Vault, SecretBox?)
    case needsSecret(SecretBox, URL)
}

enum Keychain {
    static let query: [String: Any] = [
        kSecClass as String: kSecClassGenericPassword,
        kSecAttrService as String: Bundle.main.bundleIdentifier!,
        kSecAttrAccount as String: "vault-v1"
    ]

    static func folder() throws -> URL {
        let manager = FileManager.default
        var folder = try manager.url(for: .applicationSupportDirectory, in: .userDomainMask,
                                     appropriateFor: nil, create: true).appendingPathComponent("S1")
        try manager.createDirectory(at: folder, withIntermediateDirectories: true)
        var values = URLResourceValues()
        values.isExcludedFromBackup = true
        try folder.setResourceValues(values)
        return folder
    }

    static func authenticate(_ reason: String) async throws -> LAContext {
        let context = LAContext()
        guard try await context.evaluatePolicy(.deviceOwnerAuthentication, localizedReason: reason) else {
            throw Vault.Failure.invalid
        }
        return context
    }

    static var secretKind: SecretKind? {
        UserDefaults.standard.object(forKey: "secretKind").flatMap { ($0 as? Int).flatMap { SecretKind(rawValue: UInt8($0)) } }
    }

    static func remember(_ kind: SecretKind?) {
        if let kind { UserDefaults.standard.set(Int(kind.rawValue), forKey: "secretKind") }
        else { UserDefaults.standard.removeObject(forKey: "secretKind") }
    }

    static func reset() throws {
        SecItemDelete(query as CFDictionary)
        let folder = try folder()
        for file in try FileManager.default.contentsOfDirectory(at: folder, includingPropertiesForKeys: nil) {
            try FileManager.default.removeItem(at: file)
        }
        try Vault.sync(folder)
        remember(nil)
        UserDefaults.standard.removeObject(forKey: "secretFailures")
        UserDefaults.standard.removeObject(forKey: "secretFailedAt")
    }

    static func erase() throws {
        try reset()
        let manager = FileManager.default
        Inbox.clear()
        var folders = [manager.temporaryDirectory]
        folders += manager.urls(for: .cachesDirectory, in: .userDomainMask)
        for folder in folders {
            for file in (try? manager.contentsOfDirectory(at: folder, includingPropertiesForKeys: nil)) ?? [] {
                try? manager.removeItem(at: file)
            }
        }
        if let id = Bundle.main.bundleIdentifier {
            UserDefaults.standard.removePersistentDomain(forName: id)
        }
    }

    static func protect(_ vault: Vault, kind: SecretKind?, secret: String?) async throws -> SecretBox? {
        let box: SecretBox?
        if let kind, let secret {
            let key = vault.key
            box = try await Task.detached(priority: .userInitiated) { try SecretBox.seal(key, kind: kind, secret: secret) }.value
        } else {
            box = nil
        }
        let context = try await authenticate(String(localized: "Change the vault code"))
        defer { context.invalidate() }
        var lookup = query
        lookup[kSecUseAuthenticationContext as String] = context
        let value = box?.data ?? vault.key.withUnsafeBytes { Data($0) }
        let status = SecItemUpdate(lookup as CFDictionary, [kSecValueData as String: value] as CFDictionary)
        guard status == errSecSuccess else { throw Vault.Failure.invalid }
        remember(box?.kind)
        return box
    }
}

func unlock() async throws -> UnlockResult {
    let context = try await Keychain.authenticate(String(localized: "Open Sejf S1"))
    defer { context.invalidate() }
    let manager = FileManager.default
    let folder = try Keychain.folder()
    var lookup = Keychain.query
    lookup[kSecUseAuthenticationContext as String] = context
    lookup[kSecReturnData as String] = true
    var result: CFTypeRef?
    let status = SecItemCopyMatching(lookup as CFDictionary, &result)
    if status == errSecSuccess, let bytes = result as? Data {
        if bytes.count == 32 {
            Keychain.remember(nil)
            return .opened(Vault(folder: folder, key: SymmetricKey(data: bytes)), nil)
        }
        guard let box = SecretBox(data: bytes) else { throw Vault.Failure.invalid }
        Keychain.remember(box.kind)
        return .needsSecret(box, folder)
    }
    guard status == errSecItemNotFound else { throw Vault.Failure.invalid }
    guard try manager.contentsOfDirectory(atPath: folder.path).isEmpty else { throw UnlockFailure.keyLost }
    guard let policy = SecAccessControlCreateWithFlags(nil, kSecAttrAccessibleWhenPasscodeSetThisDeviceOnly,
                                                       .userPresence, nil) else { throw Vault.Failure.invalid }
    let key = SymmetricKey(size: .bits256)
    var item = Keychain.query
    item[kSecAttrAccessControl as String] = policy
    item[kSecValueData as String] = key.withUnsafeBytes { Data($0) }
    guard SecItemAdd(item as CFDictionary, nil) == errSecSuccess else { throw Vault.Failure.invalid }
    Keychain.remember(nil)
    return .opened(Vault(folder: folder, key: key), nil)
}
