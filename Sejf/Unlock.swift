import CryptoKit
import Foundation
import LocalAuthentication
import Security

func unlock() async throws -> Vault {
    let context = LAContext()
    defer { context.invalidate() }
    guard try await context.evaluatePolicy(.deviceOwnerAuthentication,
                                            localizedReason: String(localized: "Open Sejf S1")) else { throw Vault.Failure.invalid }
    let manager = FileManager.default
    var folder = try manager.url(for: .applicationSupportDirectory, in: .userDomainMask,
                                 appropriateFor: nil, create: true).appendingPathComponent("S1")
    try manager.createDirectory(at: folder, withIntermediateDirectories: true)
    var values = URLResourceValues()
    values.isExcludedFromBackup = true
    try folder.setResourceValues(values)
    let query: [String: Any] = [
        kSecClass as String: kSecClassGenericPassword,
        kSecAttrService as String: Bundle.main.bundleIdentifier!,
        kSecAttrAccount as String: "vault-v1"
    ]
    var lookup = query
    lookup[kSecUseAuthenticationContext as String] = context
    lookup[kSecReturnData as String] = true
    var result: CFTypeRef?
    let status = SecItemCopyMatching(lookup as CFDictionary, &result)
    if status == errSecSuccess, let bytes = result as? Data, bytes.count == 32 {
        return Vault(folder: folder, key: SymmetricKey(data: bytes))
    }
    guard status == errSecItemNotFound,
          try manager.contentsOfDirectory(atPath: folder.path).isEmpty,
          let policy = SecAccessControlCreateWithFlags(nil, kSecAttrAccessibleWhenPasscodeSetThisDeviceOnly,
                                                      .userPresence, nil) else { throw Vault.Failure.invalid }
    let key = SymmetricKey(size: .bits256)
    var item = query
    item[kSecAttrAccessControl as String] = policy
    item[kSecValueData as String] = key.withUnsafeBytes { Data($0) }
    guard SecItemAdd(item as CFDictionary, nil) == errSecSuccess else { throw Vault.Failure.invalid }
    return Vault(folder: folder, key: key)
}
