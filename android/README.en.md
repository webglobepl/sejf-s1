<p align="center">
  <img src="../Sejf/Assets.xcassets/Logo.imageset/Logo.png" width="128" height="128" alt="Sejf S1 logo">
</p>

<h1 align="center">Sejf S1</h1>

<p align="center">
  A local, encrypted vault for files and notes on iPhone and Android.<br>
  <a href="../README.en.md">iPhone</a> · <b>Android</b><br>
  <a href="README.md">Polski</a> · <b>English</b>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/iOS-17%2B-000000?logo=apple&logoColor=white" alt="iOS 17+">
  <img src="https://img.shields.io/badge/Android-11%2B-3DDC84?logo=android&logoColor=white" alt="Android 11+">
  <a href="../LICENSE"><img src="https://img.shields.io/badge/license-PolyForm%20Noncommercial-orange" alt="License: PolyForm Noncommercial 1.0.0"></a>
</p>

The Android version for Android 11 or later, written in Kotlin and Jetpack Compose. It looks like the iPhone version. Dark mode is the default, with a light/dark switch in the top right corner. The app is available in English and Polish. The code went through a security review in December 2026, and every issue found was fixed in version 1.0.1. This was not an audit by an independent firm, so keep a copy of important data outside the vault too.

## Download

**[Download SejfS1-1.0.3.apk](https://github.com/webglobepl/sejf-s1/releases/download/android-v1.0.3/SejfS1-1.0.3.apk)** (all versions: [Releases](https://github.com/webglobepl/sejf-s1/releases)). Open the file on the phone and allow installs from this source. A screen lock is required.

## Building

You need JDK 17 and the Android SDK (platform 36).

```sh
cd android
./gradlew assembleDebug
./gradlew installDebug
```

The APK is in `app/build/outputs/apk/debug/`. Build a release version with `./gradlew assembleRelease`. It needs your own signing key. Google Play publishing steps and store texts (in Polish): [`PLAY_STORE.md`](../PLAY_STORE.md). Huawei AppGallery: [`HUAWEI_APPGALLERY.md`](../HUAWEI_APPGALLERY.md).

## How it works

- The file format is the same as on iOS: AES-GCM, with encrypted names and contents, and large files split into 1 MiB blocks. Notes use the same format too.
- The 256-bit vault key is encrypted with an Android Keystore key. That key requires Class 3 (Strong) biometrics or the screen lock on every unlock. Data is stored in `noBackupFilesDir` and backup is turned off. Every file, note and key write ends by syncing the file and its folder to disk, so a sudden power loss cannot leave a moved file without a copy.
- **Vault PIN or password (optional):** in Settings you can add your own PIN (at least 6 digits) or password (at least 8 characters). The vault key is then also encrypted with a key derived from that code (PBKDF2-HMAC-SHA256, 600,000 iterations), so unlocking the phone alone is not enough. After 5 wrong attempts, further attempts are delayed for longer and longer. A forgotten code means losing the vault contents.
- **Move to Vault:** system file picker → “Move” or “Copy only”. With “Move”, Sejf first saves and verifies the encrypted copy. Only then does it delete the original, and only if neither the original nor the copy changed since the check. Android usually has no trash for files.
- **Share / Open with:** Sejf S1 appears in the app list. A shared file can only be copied, and the original stays where it is.
- **Preview** of images, PDF files and text (up to 256 MB) happens inside the app. The decrypted content stays in memory only (`memfd`) and never reaches the disk. Export writes the decrypted file directly to the chosen location.
- The vault locks when the app goes to the background, when the screen turns off, and after 5 minutes of inactivity. While the system file picker is open, it locks after 3 minutes in the background.
- `FLAG_SECURE` hides the contents from screenshots and recent apps. The app hides other apps’ overlays and ignores touches through them (tapjacking protection), and accessibility services that are not accessibility tools cannot read the contents (Android 14+).
- Text copied from the vault is marked as sensitive (Android 13+ hides it in the clipboard preview) and is cleared from the clipboard when the vault locks. The keyboard is told not to learn words from notes.
- File names from other apps are stripped of control and invisible characters (such as text direction overrides) and shortened to 255 bytes.
- A damaged file or note no longer blocks the vault: it appears under “Damaged items”, where you can remove it. If the vault key is lost (for example after removing the screen lock), the app explains this and lets you create a new vault.

## Limitations

- Removing the screen lock, uninstalling the app or clearing its data means losing access to the vault. There is no key recovery.
- The key is bound to the device, so files from an iPhone cannot be opened on Android without moving the key.
- Without your own PIN or password, the vault is as secure as the screen lock: anyone who knows the phone’s code can also open the vault.
- Encryption detects any change inside a file, but not replacing a whole file or note with an older version of it, or deleting a file, by someone with access to the app’s private data (for example on a rooted phone).

## Tests

```sh
cd android
./gradlew testDebugUnitTest
```

The tests cover file encryption and decryption, corrupted data, damaged items next to valid ones, the note size limit, file name cleanup, the older format without blocks, duplicates, name conflicts, cancellation, moving, notes, the vault PIN and password, and reading files written by the iOS version (`app/src/test/resources/ios`).

## Author and license

Maciej Malinowski - [webglobe.pl](https://webglobe.pl) · [PolyForm Noncommercial 1.0.0](../LICENSE)

You may use, read and modify the code for noncommercial purposes. Commercial use, including selling the app or products based on it, requires separate permission from the author.
