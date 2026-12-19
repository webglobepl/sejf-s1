<p align="center">
  <img src="../Sejf/Assets.xcassets/Logo.imageset/Logo.png" width="128" height="128" alt="Logo Sejf S1">
</p>

<h1 align="center">Sejf S1</h1>

<p align="center">
  Lokalny, szyfrowany sejf na pliki i notatki na iPhone’a i Androida.<br>
  <a href="../README.md">iPhone</a> · <b>Android</b><br>
  <b>Polski</b> · <a href="README.en.md">English</a>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/iOS-17%2B-000000?logo=apple&logoColor=white" alt="iOS 17+">
  <img src="https://img.shields.io/badge/Android-11%2B-3DDC84?logo=android&logoColor=white" alt="Android 11+">
  <a href="../LICENSE"><img src="https://img.shields.io/badge/license-PolyForm%20Noncommercial-orange" alt="License: PolyForm Noncommercial 1.0.0"></a>
</p>

Wersja na Androida 11 lub nowszego, napisana w Kotlinie i Jetpack Compose. Wygląd odpowiada wersji na iPhone’a. Domyślnie działa tryb ciemny, a przełącznik jasny/ciemny jest w prawym górnym rogu. Aplikacja obsługuje język polski i angielski. To prototyp: testuj go na kopiach danych. Nie przeszedł audytu bezpieczeństwa.

## Pobieranie

**[Pobierz SejfS1-1.0.apk](https://github.com/webglobepl/sejf-s1/releases/download/android-v1.0/SejfS1-1.0.apk)** (wszystkie wersje: [Releases](https://github.com/webglobepl/sejf-s1/releases)). Otwórz plik na telefonie i zezwól na instalację z tego źródła. Wymagana jest blokada ekranu.

## Budowanie

Wymagane są JDK 17 i Android SDK (platforma 36).

```sh
cd android
./gradlew assembleDebug
./gradlew installDebug
```

Plik APK znajdziesz w `app/build/outputs/apk/debug/`. Wersję do publikacji zbudujesz poleceniem `./gradlew assembleRelease`. Wymaga ona własnego klucza podpisu. Instrukcja publikacji w Google Play i gotowe teksty do sklepu: [`PLAY_STORE.md`](../PLAY_STORE.md). Huawei AppGallery: [`HUAWEI_APPGALLERY.md`](../HUAWEI_APPGALLERY.md).

## Jak działa

- Format plików jest taki sam jak w iOS: AES-GCM, nazwy i treść są szyfrowane, duże pliki są dzielone na bloki po 1 MiB. Notatki też mają ten sam format.
- Klucz sejfu (256 bitów) jest zaszyfrowany kluczem z Android Keystore. Ten klucz wymaga biometrii klasy Strong albo blokady ekranu przy każdym odblokowaniu. Dane leżą w `noBackupFilesDir`, a kopia zapasowa jest wyłączona.
- **Przenieś do sejfu:** systemowy wybór pliku → „Przenieś” albo „Tylko skopiuj”. Przy „Przenieś” Sejf najpierw zapisuje i sprawdza zaszyfrowaną kopię. Dopiero potem usuwa oryginał, jeśli od sprawdzenia nie zmienił się ani oryginał, ani kopia. Android zwykle nie ma kosza na pliki.
- **Udostępnij / Otwórz w:** Sejf S1 pojawia się na liście aplikacji. Udostępniony plik można tylko skopiować, a oryginał zostaje na miejscu.
- **Podgląd** obrazów, plików PDF i tekstu działa wewnątrz aplikacji. Odszyfrowana kopia trafia do prywatnego katalogu cache i jest usuwana po zamknięciu podglądu, przy blokadzie i przy starcie. Eksport zapisuje odszyfrowany plik bezpośrednio we wskazanym miejscu.
- Sejf blokuje się, gdy aplikacja przechodzi w tło. Gdy otwarty jest systemowy wybór pliku, blokuje się po 3 minutach w tle. `FLAG_SECURE` ukrywa zawartość na zrzutach ekranu i w ostatnich aplikacjach.

## Ograniczenia

- Usunięcie blokady ekranu, odinstalowanie aplikacji albo wyczyszczenie jej danych oznacza utratę dostępu do sejfu. Nie ma odzyskiwania klucza.
- Klucz jest przypisany do urządzenia, więc plików z iPhone’a nie da się otworzyć na Androidzie bez przeniesienia klucza.

## Testy

```sh
cd android
./gradlew testDebugUnitTest
```

Testy obejmują szyfrowanie i odczyt plików, uszkodzone dane, stary format bez bloków, duplikaty, konflikt nazw, anulowanie, przenoszenie, notatki oraz odczyt plików zapisanych przez wersję iOS (`app/src/test/resources/ios`).

## Autor i licencja

Maciej Malinowski - [webglobe.pl](https://webglobe.pl) · [PolyForm Noncommercial 1.0.0](../LICENSE)

Możesz używać, czytać i zmieniać kod w celach niekomercyjnych. Użycie komercyjne, w tym sprzedaż aplikacji lub opartych na niej produktów, wymaga osobnej zgody autora.
