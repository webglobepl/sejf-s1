<p align="center">
  <img src="Sejf/Assets.xcassets/Logo.imageset/Logo.png" width="128" height="128" alt="Sejf S1 logo">
</p>

<h1 align="center">Sejf S1</h1>

<p align="center">
  A local, encrypted vault for files and notes on iPhone and Android.<br>
  <b>iPhone</b> · <a href="android/README.en.md">Android</a><br>
  <a href="README.md">Polski</a> · <b>English</b>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/iOS-17%2B-000000?logo=apple&logoColor=white" alt="iOS 17+">
  <img src="https://img.shields.io/badge/Android-11%2B-3DDC84?logo=android&logoColor=white" alt="Android 11+">
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-PolyForm%20Noncommercial-orange" alt="License: PolyForm Noncommercial 1.0.0"></a>
</p>

No account, server or subscription. Files and notes are encrypted with AES-GCM using a key stored in the iPhone keychain. Requires iOS 17 or later. The app is available in English and Polish. This is a prototype: test it with copies of your data. It has not had a security audit.

## Quick start

1. Open `SejfS1.xcodeproj` in Xcode and add your Apple Account in Xcode settings.
2. In **Signing & Capabilities**, choose your team (Personal Team) and a unique Bundle Identifier.
3. Connect an iPhone that has a passcode, select it as the run destination and click **Run**. Turn on Developer Mode if iOS asks.
4. A free provisioning profile expires after 7 days. Run the project from Xcode again without deleting the app, and your data is kept.

Publishing as an unlisted App Store app (in Polish): [APP_STORE.md](APP_STORE.md). Privacy policy: [PRIVACY.md](PRIVACY.md#english).

## How to use

- **Add a file:** “Move to Vault” → choose a file → “Move” or “Copy only”.
- **From Files or another app:** “Share” or “Open in” → “Sejf S1” → unlock and confirm.
- **Preview and export:** tap a file name to preview it. The “…” menu exports or removes the file.
- **Notes:** “New note”. Changes are saved automatically. Swipe left on a note to delete it.
- **Lock:** tap “Lock” or send the app to the background.

## What happens to the original

- With “Move”, Sejf first saves an encrypted copy and verifies it byte by byte. Only then does it move the original to the trash, and only if neither the original nor the copy changed since the check.
- “Copy only”, cancelling and any error leave the original where it is.
- Identical content does not create a duplicate. If the vault already has a different file with the same name, Sejf reports a conflict and the original stays where it is.
- With “Open in”, iOS may pass the file itself or a copy. For a copy or read-only access, Sejf only offers to copy the file and says that the original stays where it is. Sejf deletes the copy provided by iOS after the import, after cancelling, or when the vault locks.
- iOS does not let apps add their own “Add to Vault” item to the Files context menu next to “Tags”.
- Deleting from iCloud Drive affects all devices. The file may remain visible in Recently Deleted. [Apple Support](https://support.apple.com/en-us/104953)

## Security and limitations

- File names, file contents, and note titles and text are encrypted. Large files are processed in 1 MiB blocks. File sizes, the number of files and dates may remain visible.
- The key is bound to the device. Anyone who knows the iPhone passcode can unlock the vault.
- There is no backup and no key recovery. Deleting the app, losing the phone or turning off the passcode means losing the data. Keep a separate safe copy.
- Preview and export create a decrypted copy in the app’s private temporary folder. Sejf deletes it when you close the preview, when the vault locks, or on the next launch. An exported file is no longer protected.
- File size is limited only by free space. Keep the app on screen while importing.
- A damaged header in one encrypted file can prevent the list from loading.

## Languages

Source strings in the code are in English. The Polish translation is in `Sejf/Localizable.xcstrings`, and the Face ID description is in `Sejf/InfoPlist.xcstrings`. The app follows the iPhone language settings.

## Tests on macOS

```sh
swiftc -warnings-as-errors Sejf/Vault.swift Tests/main.swift -o /tmp/sejf-s1-tests && /tmp/sejf-s1-tests; rm -f /tmp/sejf-s1-tests
```

The tests cover file encryption and decryption, duplicates, name conflicts, corrupted data, cancellation and notes.

## Author and license

Maciej Malinowski - [webglobe.pl](https://webglobe.pl) · [PolyForm Noncommercial 1.0.0](LICENSE)

You may use, read and modify the code for noncommercial purposes. Commercial use, including selling the app or products based on it, requires separate permission from the author.
