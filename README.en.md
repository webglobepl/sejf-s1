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

No account, server or subscription. Files and notes are encrypted with AES-GCM using a key stored in the iPhone keychain. Requires iOS 17 or later. The app is available in English and Polish. The code went through a security review in December 2026, and the issues found were fixed in version 1.0.1. This was not an audit by an independent firm, so keep a copy of important data outside the vault too.

## Android screenshots

<p align="center">
  <a href="android/play/screenshots/en/1-unlock.png"><img src="android/play/screenshots/en/1-unlock.png" width="21%" alt="Unlocking the vault"></a>
  <a href="android/play/screenshots/en/2-vault.png"><img src="android/play/screenshots/en/2-vault.png" width="21%" alt="Files and notes"></a>
  <a href="android/play/screenshots/en/3-pdf-preview.png"><img src="android/play/screenshots/en/3-pdf-preview.png" width="21%" alt="PDF preview"></a>
  <a href="android/play/screenshots/en/4-note.png"><img src="android/play/screenshots/en/4-note.png" width="21%" alt="Editing a note"></a>
</p>

[All six screenshots](android/play/screenshots/en/) · [Promotional graphics in Polish](media/)

## Quick start

1. Open `SejfS1.xcodeproj` in Xcode and add your Apple Account in Xcode settings.
2. In **Signing & Capabilities**, choose your team (Personal Team) and a unique Bundle Identifier.
3. Connect an iPhone that has a passcode, select it as the run destination and click **Run**. Turn on Developer Mode if iOS asks.
4. A free provisioning profile expires after 7 days. Run the project from Xcode again without deleting the app, and your data is kept.

Publishing as an unlisted App Store app (in Polish): [APP_STORE.md](APP_STORE.md). Privacy policy: [PRIVACY.md](PRIVACY.md#english).

## How to use

- **Add a file:** “Move to Vault” → “File” → choose a file → “Move” or “Copy only”.
- **Photo or video from the library:** “Move to Vault” → “Photo or video”. With “Move”, iOS asks for permission to delete the original after encryption; it goes to Recently Deleted.
- **From Files or another app:** “Share” or “Open in” → “Sejf S1” → unlock and confirm.
- **Preview and export:** tap a file name to preview it. The “…” menu exports or removes the file.
- **Notes:** “New note”. Changes are saved automatically. Swipe left on a note to delete it.
- **Lock:** tap “Lock” or send the app to the background.
- **Vault PIN or password (optional):** Settings (gear icon) → “Set PIN” (at least 6 digits) or “Set password” (at least 8 characters). The vault then opens only after Face ID or the iPhone passcode and this code. A forgotten code means losing the vault contents.
- **Disguised icon:** Settings → “App icon” → Calculator, Notes, Weather or Clock. Only the icon changes; the name under it stays “Sejf S1”.
- **Erase without a trace:** on the PIN or password screen, “Erase Sejf without a trace” deletes files, notes, the keychain key and settings. Remove the app itself from the Home Screen afterwards.

## What happens to the original

- With “Move”, Sejf first saves an encrypted copy and verifies it byte by byte. Only then does it move the original to the trash, and only if neither the original nor the copy changed since the check.
- “Copy only”, cancelling and any error leave the original where it is.
- Identical content does not create a duplicate. If the vault already has a different file with the same name, Sejf reports a conflict and the original stays where it is.
- With “Open in”, iOS may pass the file itself or a copy. For a copy or read-only access, Sejf only offers to copy the file and says that the original stays where it is. Sejf deletes the copy provided by iOS after the import, after cancelling, or when the vault locks.
- iOS does not let apps add their own “Add to Vault” item to the Files context menu next to “Tags”.
- Deleting from iCloud Drive affects all devices. The file may remain visible in Recently Deleted. [Apple Support](https://support.apple.com/en-us/104953)

## Security and limitations

- File names, file contents, and note titles and text are encrypted. Large files are processed in 1 MiB blocks. File sizes, the number of files and dates may remain visible.
- The key is bound to the device. Without your own PIN or password, anyone who knows the iPhone passcode can unlock the vault. With a PIN or password, the keychain key is also encrypted with a key derived from that code (PBKDF2-HMAC-SHA256, 600,000 iterations), and after 5 wrong attempts further attempts are delayed for longer and longer.
- File and note writes end with a full sync to disk (`F_FULLFSYNC`) before the original goes to the trash.
- Alerts showing file and note names close when the app becomes inactive, so they do not appear in the app switcher. Text copied from the vault does not go to other devices through Universal Clipboard and is cleared when the vault locks. Third-party keyboards and Apple Intelligence Writing Tools are turned off in the app.
- There is no backup and no key recovery. Deleting the app, losing the phone or turning off the passcode means losing the data. Keep a separate safe copy.
- Preview and export create a decrypted copy in the app’s private temporary folder. Sejf deletes it when you close the preview, when the vault locks, or on the next launch. An exported file is no longer protected.
- File size is limited only by free space. Keep the app on screen while importing.
- A damaged file or note appears under “Damaged items”, where you can remove it. The rest of the vault keeps working. If the key is lost (for example after turning off the iPhone passcode), the app explains this and lets you create a new vault.
- Encryption detects any change inside a file, but not replacing a whole file or note with an older version of it, or deleting a file, by someone with access to the app’s data.

## Languages

Source strings in the code are in English. The Polish translation is in `Sejf/Localizable.xcstrings`, and the Face ID description is in `Sejf/InfoPlist.xcstrings`. The app follows the iPhone language settings. Since version 1.1.0 you can change it in Sejf Settings (system, Polish or English). The new language applies after the app restarts.

## Tests on macOS

```sh
swiftc -warnings-as-errors Sejf/Vault.swift Sejf/Secret.swift Tests/main.swift -o /tmp/sejf-s1-tests && /tmp/sejf-s1-tests; rm -f /tmp/sejf-s1-tests
```

The tests cover file encryption and decryption, duplicates, name conflicts, corrupted data, damaged items next to valid ones, the note size limit, cancellation, notes, and the vault PIN and password.

## Author and license

Maciej Malinowski - [webglobe.pl](https://webglobe.pl) · [PolyForm Noncommercial 1.0.0](LICENSE)

You may use, read and modify the code for noncommercial purposes. Commercial use, including selling the app or products based on it, requires separate permission from the author.
