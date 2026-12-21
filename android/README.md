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

Wersja na Androida 11 lub nowszego, napisana w Kotlinie i Jetpack Compose. Wygląd odpowiada wersji na iPhone’a. Domyślnie działa tryb ciemny, a przełącznik jasny/ciemny jest w prawym górnym rogu. Aplikacja obsługuje język polski i angielski. Kod przeszedł przegląd bezpieczeństwa w grudniu 2026 r., a wszystkie znalezione problemy poprawiono w wersji 1.0.1. Nie był to audyt niezależnej firmy, więc ważne dane trzymaj też w kopii poza sejfem.

## Pobieranie

**[Pobierz SejfS1-1.1.0.apk](https://github.com/webglobepl/sejf-s1/releases/download/android-v1.1.0/SejfS1-1.1.0.apk)** (wszystkie wersje: [Releases](https://github.com/webglobepl/sejf-s1/releases)). Otwórz plik na telefonie i zezwól na instalację z tego źródła. Wymagana jest blokada ekranu.

## Budowanie

Wymagane są JDK 17 i Android SDK (platforma 36).

```sh
cd android
./gradlew assembleFullDebug
./gradlew installFullDebug
```

Plik APK znajdziesz w `app/build/outputs/apk/full/debug/`. Wersję do publikacji zbudujesz poleceniem `./gradlew assembleFullRelease`. Wariant `play` do Google Play nie ma ukrywania aplikacji ani ikony w przebraniu. Wymaga ona klucza podpisu wskazanego w `android/keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`; plik nie trafia do repozytorium). Instrukcja publikacji w Google Play i gotowe teksty do sklepu: [`PLAY_STORE.md`](../PLAY_STORE.md). Huawei AppGallery: [`HUAWEI_APPGALLERY.md`](../HUAWEI_APPGALLERY.md).

## Jak działa

- Format plików jest taki sam jak w iOS: AES-GCM, nazwy i treść są szyfrowane, duże pliki są dzielone na bloki po 1 MiB. Notatki też mają ten sam format.
- Klucz sejfu (256 bitów) jest zaszyfrowany kluczem z Android Keystore. Ten klucz wymaga biometrii klasy Strong albo blokady ekranu przy każdym odblokowaniu. Dane leżą w `noBackupFilesDir`, a kopia zapasowa jest wyłączona. Zapis pliku, notatki i klucza kończy się synchronizacją pliku i katalogu na dysku, więc nagłe wyłączenie telefonu nie zostawi przeniesionego pliku bez kopii.
- **PIN lub hasło sejfu (opcjonalne):** w Ustawieniach można dodać własny PIN (co najmniej 6 cyfr) albo hasło (co najmniej 8 znaków). Klucz sejfu jest wtedy dodatkowo zaszyfrowany kluczem wyprowadzonym z kodu (PBKDF2-HMAC-SHA256, 600 000 iteracji), więc samo odblokowanie telefonu nie wystarczy. Po 5 błędnych próbach kolejne są wstrzymywane na coraz dłużej. Zapomniany kod oznacza utratę zawartości sejfu. Na ekranie kodu jest wtedy „Usuń Sejf i aplikację”: kasuje zawartość, klucze z Keystore, ustawienia i profil z ukrytymi aplikacjami, a potem otwiera systemowe okno odinstalowania.
- **Przenieś do sejfu:** do wyboru „Plik” (systemowy wybór pliku), „Galeria” (systemowy wybór zdjęć) i „Aplikacja (ukryj ją)”. Dla pliku i zdjęcia: „Przenieś” albo „Tylko skopiuj”. Przy „Przenieś” Sejf najpierw zapisuje i sprawdza zaszyfrowaną kopię. Dopiero potem usuwa oryginał, jeśli od sprawdzenia nie zmienił się ani oryginał, ani kopia. Android zwykle nie ma kosza na pliki.
- **Ukrywanie aplikacji:** „Aplikacja (ukryj ją)” pokazuje aplikacje z ekranu głównego. Za pierwszym razem Sejf tworzy profil służbowy „Sejf” i zostaje jego właścicielem (`DevicePolicyManager`). Wybrana aplikacja jest instalowana w tym profilu i ukrywana (`setApplicationHidden`). Sejf proponuje odinstalowanie widocznej kopii albo, dla aplikacji systemowych, jej wyłączenie. Ukryte aplikacje są w sekcji „Ukryte aplikacje”: dotknięcie otwiera aplikację, przy następnym odblokowaniu Sejfu znowu się chowa. „Przywróć” wyjmuje ją z ukrycia.
- **Ikona w przebraniu:** w Ustawieniach Sejf może udawać Kalkulator, Notatki, Pogodę albo Zegar (osobne `activity-alias` z własną ikoną i nazwą). W przebraniu Sejf nie pojawia się w menu Udostępnij.
- **Język:** w Ustawieniach systemowy, polski albo angielski. Na Androidzie 13+ wybór jest zapisany jako język aplikacji w systemie.
- **Udostępnij / Otwórz w:** Sejf S1 pojawia się na liście aplikacji. Udostępniony plik można tylko skopiować, a oryginał zostaje na miejscu.
- **Podgląd** obrazów, plików PDF i tekstu (do 256 MB) działa wewnątrz aplikacji. Odszyfrowana treść jest tylko w pamięci (`memfd`) i nie trafia na dysk. Eksport zapisuje odszyfrowany plik bezpośrednio we wskazanym miejscu.
- Sejf blokuje się, gdy aplikacja przechodzi w tło, po wyłączeniu ekranu i po 5 minutach bezczynności. Gdy otwarty jest systemowy wybór pliku, blokuje się po 3 minutach w tle.
- `FLAG_SECURE` ukrywa zawartość na zrzutach ekranu i w ostatnich aplikacjach. Aplikacja ukrywa nakładki innych aplikacji i ignoruje dotyk przez nie (ochrona przed tapjackingiem), a usługi dostępności spoza listy narzędzi dostępności nie widzą treści (Android 14+).
- Tekst skopiowany z sejfu jest oznaczony jako poufny (Android 13+ nie pokazuje go w podglądzie schowka) i jest usuwany ze schowka przy blokadzie. Klawiatura dostaje flagę, żeby nie uczyła się słów z notatek.
- Nazwy plików z innych aplikacji są oczyszczane ze znaków sterujących i niewidocznych (np. odwrócenie kierunku tekstu) i skracane do 255 bajtów.
- Uszkodzony plik albo notatka nie blokuje sejfu: trafia do sekcji „Uszkodzone elementy”, skąd można go usunąć. Jeśli klucz sejfu przepadnie (np. po wyłączeniu blokady ekranu), aplikacja to wyjaśnia i pozwala założyć nowy sejf.

## Ograniczenia

- Usunięcie blokady ekranu, odinstalowanie aplikacji albo wyczyszczenie jej danych oznacza utratę dostępu do sejfu. Nie ma odzyskiwania klucza.
- Klucz jest przypisany do urządzenia, więc plików z iPhone’a nie da się otworzyć na Androidzie bez przeniesienia klucza.
- Ukryte aplikacje startują w profilu od zera (trzeba się zalogować ponownie), a ich dane nie są szyfrowane przez Sejf. Gdy aplikacja jest otwarta z Sejfu, do następnego odblokowania widać ją w zakładce służbowej. Na telefonie, który ma już profil służbowy, ukrywanie nie działa.
- Bez własnego PIN-u lub hasła sejf jest tak bezpieczny jak blokada ekranu: kto zna kod telefonu, otworzy też sejf.
- Szyfrowanie wykrywa każdą zmianę w pliku, ale nie wykrywa podmiany całego pliku lub notatki na jej starszą wersję ani usunięcia pliku przez kogoś z dostępem do prywatnych danych aplikacji (np. na telefonie z rootem).

## Testy

```sh
cd android
./gradlew testFullDebugUnitTest testPlayDebugUnitTest
```

Testy obejmują szyfrowanie i odczyt plików, uszkodzone dane, uszkodzone elementy obok poprawnych, limit rozmiaru notatek, oczyszczanie nazw, stary format bez bloków, duplikaty, konflikt nazw, anulowanie, przenoszenie, notatki, PIN i hasło sejfu oraz odczyt plików zapisanych przez wersję iOS (`app/src/test/resources/ios`).

## Autor i licencja

Maciej Malinowski - [webglobe.pl](https://webglobe.pl) · [PolyForm Noncommercial 1.0.0](../LICENSE)

Możesz używać, czytać i zmieniać kod w celach niekomercyjnych. Użycie komercyjne, w tym sprzedaż aplikacji lub opartych na niej produktów, wymaga osobnej zgody autora.
