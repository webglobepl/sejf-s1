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

The Android version for Android 11 or later, written in Kotlin and Jetpack Compose. It looks like the iPhone version. Dark mode is the default, with a light/dark switch in the top right corner. The app is available in English and Polish. This is a prototype: test it with copies of your data. It has not had a security audit.

## Download

**[Download SejfS1-1.0.apk](https://github.com/webglobepl/sejf-s1/releases/download/android-v1.0/SejfS1-1.0.apk)** (all versions: [Releases](https://github.com/webglobepl/sejf-s1/releases)). Open the file on the phone and allow installs from this source. A screen lock is required.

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
- The 256-bit vault key is encrypted with an Android Keystore key. That key requires Class 3 (Strong) biometrics or the screen lock on every unlock. Data is stored in `noBackupFilesDir` and backup is turned off.
- **Move to Vault:** system file picker → “Move” or “Copy only”. With “Move”, Sejf first saves and verifies the encrypted copy. Only then does it delete the original, and only if neither the original nor the copy changed since the check. Android usually has no trash for files.
- **Share / Open with:** Sejf S1 appears in the app list. A shared file can only be copied, and the original stays where it is.
- **Preview** of images, PDF files and text happens inside the app. The decrypted copy goes to the private cache folder and is deleted when the preview closes, when the vault locks, and at launch. Export writes the decrypted file directly to the chosen location.
- The vault locks when the app goes to the background. While the system file picker is open, it locks after 3 minutes in the background. `FLAG_SECURE` hides the contents from screenshots and recent apps.

## Limitations

- Removing the screen lock, uninstalling the app or clearing its data means losing access to the vault. There is no key recovery.
- The key is bound to the device, so files from an iPhone cannot be opened on Android without moving the key.

## Tests

```sh
cd android
./gradlew testDebugUnitTest
```

The tests cover file encryption and decryption, corrupted data, the older format without blocks, duplicates, name conflicts, cancellation, moving, notes, and reading files written by the iOS version (`app/src/test/resources/ios`).

## Author and license

Maciej Malinowski - [webglobe.pl](https://webglobe.pl) · [PolyForm Noncommercial 1.0.0](../LICENSE)

You may use, read and modify the code for noncommercial purposes. Commercial use, including selling the app or products based on it, requires separate permission from the author.
