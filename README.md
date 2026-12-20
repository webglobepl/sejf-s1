<p align="center">
  <img src="Sejf/Assets.xcassets/Logo.imageset/Logo.png" width="128" height="128" alt="Logo Sejf S1">
</p>

<h1 align="center">Sejf S1</h1>

<p align="center">
  Lokalny, szyfrowany sejf na pliki i notatki na iPhone’a i Androida.<br>
  <b>iPhone</b> · <a href="android/README.md">Android</a><br>
  <b>Polski</b> · <a href="README.en.md">English</a>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/iOS-17%2B-000000?logo=apple&logoColor=white" alt="iOS 17+">
  <img src="https://img.shields.io/badge/Android-11%2B-3DDC84?logo=android&logoColor=white" alt="Android 11+">
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-PolyForm%20Noncommercial-orange" alt="License: PolyForm Noncommercial 1.0.0"></a>
</p>

Bez konta, serwera i abonamentu. Pliki i notatki są szyfrowane AES-GCM kluczem zapisanym w pęku kluczy iPhone’a. Aplikacja wymaga iOS 17 lub nowszego, obsługuje język polski i angielski. Kod przeszedł przegląd bezpieczeństwa w grudniu 2026 r., a znalezione problemy poprawiono w wersji 1.0.1. Nie był to audyt niezależnej firmy, więc ważne dane trzymaj też w kopii poza sejfem.

## Zrzuty ekranu z Androida

<p align="center">
  <a href="android/play/screenshots/pl/1-odblokowanie.png"><img src="android/play/screenshots/pl/1-odblokowanie.png" width="21%" alt="Odblokowanie sejfu"></a>
  <a href="android/play/screenshots/pl/2-sejf.png"><img src="android/play/screenshots/pl/2-sejf.png" width="21%" alt="Pliki i notatki"></a>
  <a href="android/play/screenshots/pl/3-podglad-pdf.png"><img src="android/play/screenshots/pl/3-podglad-pdf.png" width="21%" alt="Podgląd PDF"></a>
  <a href="android/play/screenshots/pl/4-notatka.png"><img src="android/play/screenshots/pl/4-notatka.png" width="21%" alt="Edycja notatki"></a>
</p>

[Wszystkie zrzuty i grafiki promocyjne](media/) · [Strona aplikacji](https://www.webglobe.pl/aplikacje/sejf-s1/)

## Szybki start

1. Otwórz `SejfS1.xcodeproj` w Xcode i dodaj swoje konto Apple w ustawieniach Xcode.
2. W **Signing & Capabilities** wybierz swój zespół (Personal Team) i unikalny Bundle Identifier.
3. Podłącz iPhone’a z ustawionym kodem, wybierz go jako cel i kliknij **Run**. Jeśli iOS poprosi, włącz tryb deweloperski.
4. Darmowy profil wygasa po 7 dniach. Uruchom projekt ponownie z Xcode, bez usuwania aplikacji, a dane zostaną zachowane.

Publikacja w App Store jako aplikacja niepubliczna: [APP_STORE.md](APP_STORE.md). Polityka prywatności: [PRIVACY.md](PRIVACY.md).

## Jak używać

- **Dodanie pliku:** „Przenieś do sejfu” → „Plik” → wybierz plik → „Przenieś” albo „Tylko skopiuj”.
- **Zdjęcie lub wideo z galerii:** „Przenieś do sejfu” → „Zdjęcie lub wideo”. Przy „Przenieś” iOS po zaszyfrowaniu poprosi o zgodę na usunięcie oryginału, który trafi do „Ostatnio usuniętych”.
- **Z aplikacji Pliki lub innej aplikacji:** „Udostępnij” lub „Otwórz w” → „Sejf S1” → odblokuj i potwierdź.
- **Podgląd i eksport:** stuknij nazwę pliku, aby otworzyć podgląd. Menu „…” pozwala wyeksportować lub usunąć plik.
- **Notatki:** „Nowa notatka”. Zmiany zapisują się automatycznie. Aby usunąć notatkę, przesuń ją w lewo.
- **Blokada:** „Zablokuj” albo przejście aplikacji w tło.
- **PIN lub hasło sejfu (opcjonalne):** Ustawienia (ikona koła zębatego) → „Ustaw PIN” (co najmniej 6 cyfr) albo „Ustaw hasło” (co najmniej 8 znaków). Sejf otworzy się dopiero po Face ID lub kodzie iPhone’a i podaniu tego kodu. Zapomniany kod oznacza utratę zawartości sejfu.
- **Ikona w przebraniu:** Ustawienia → „Ikona aplikacji” → Kalkulator, Notatki, Pogoda albo Zegar. Zmienia się tylko ikona, nazwa pod nią zostaje „Sejf S1”.
- **Usunięcie bez śladu:** na ekranie PIN-u lub hasła „Usuń Sejf bez śladu” kasuje pliki, notatki, klucz z pęku kluczy i ustawienia. Samą aplikację usuwa się potem z ekranu początkowego.

## Co dzieje się z oryginałem

- Przy „Przenieś” Sejf najpierw zapisuje zaszyfrowaną kopię i sprawdza ją bajt po bajcie. Dopiero potem przenosi oryginał do kosza, pod warunkiem że ani oryginał, ani kopia nie zmieniły się od sprawdzenia.
- „Tylko skopiuj”, anulowanie i każdy błąd pozostawiają oryginał na miejscu.
- Identyczna zawartość nie tworzy duplikatu. Gdy w sejfie jest inny plik o tej samej nazwie, Sejf zgłasza konflikt, a oryginał zostaje na miejscu.
- Przy „Otwórz w” iOS może przekazać sam plik albo kopię. Przy kopii lub dostępie tylko do odczytu Sejf pozwala wyłącznie skopiować plik i informuje, że oryginał zostaje na miejscu. Kopię przekazaną przez iOS Sejf usuwa po imporcie, anulowaniu lub zablokowaniu.
- iOS nie pozwala dodać własnej pozycji „Do Sejfu” w menu kontekstowym Plików obok „Tagi”.
- Usunięcie z iCloud Drive obejmuje wszystkie urządzenia. Plik może być widoczny w Ostatnio usuniętych. [Informacje Apple](https://support.apple.com/pl-pl/104953)

## Bezpieczeństwo i ograniczenia

- Szyfrowane są nazwy plików, ich zawartość oraz tytuły i treść notatek. Duże pliki są przetwarzane w blokach po 1 MiB. Widoczne mogą pozostać rozmiary, liczba plików i daty.
- Klucz jest przypisany do urządzenia. Bez własnego PIN-u lub hasła każdy, kto zna kod iPhone’a, może odblokować sejf. Z PIN-em lub hasłem klucz w pęku kluczy jest dodatkowo zaszyfrowany kluczem wyprowadzonym z kodu (PBKDF2-HMAC-SHA256, 600 000 iteracji), a po 5 błędnych próbach kolejne są wstrzymywane na coraz dłużej.
- Zapis plików i notatek kończy się pełną synchronizacją z dyskiem (`F_FULLFSYNC`), zanim oryginał trafi do kosza.
- Alerty z nazwami plików i notatek zamykają się, gdy aplikacja traci aktywność, więc nie trafiają do podglądu w przełączniku aplikacji. Tekst skopiowany z sejfu nie trafia do schowka na innych urządzeniach i jest usuwany przy blokadzie. Klawiatury innych firm i narzędzia pisania Apple Intelligence są w aplikacji wyłączone.
- Sejf nie ma kopii zapasowej ani odzyskiwania klucza. Usunięcie aplikacji, utrata telefonu albo wyłączenie kodu oznacza utratę danych. Zachowaj osobną bezpieczną kopię.
- Podgląd i eksport tworzą odszyfrowaną kopię w prywatnym katalogu tymczasowym aplikacji. Sejf usuwa ją po zamknięciu, zablokowaniu albo przy następnym uruchomieniu. Wyeksportowany plik nie jest już chroniony.
- Rozmiar pliku ogranicza tylko wolne miejsce. Podczas importu pozostaw aplikację na ekranie.
- Uszkodzony plik lub notatka trafia do sekcji „Uszkodzone elementy”, skąd można go usunąć. Reszta sejfu działa normalnie. Jeśli klucz przepadnie (np. po wyłączeniu kodu iPhone’a), aplikacja to wyjaśnia i pozwala założyć nowy sejf.
- Szyfrowanie wykrywa każdą zmianę w pliku, ale nie wykrywa podmiany całego pliku lub notatki na jej starszą wersję ani usunięcia pliku przez kogoś z dostępem do danych aplikacji.

## Języki

Teksty bazowe w kodzie są po angielsku. Tłumaczenie polskie znajduje się w `Sejf/Localizable.xcstrings`, a opis Face ID w `Sejf/InfoPlist.xcstrings`. Aplikacja wybiera język zgodnie z ustawieniami iPhone’a. Od wersji 1.1.0 można go zmienić w Ustawieniach Sejfu (systemowy, polski lub angielski). Nowy język działa po ponownym uruchomieniu aplikacji.

## Testy na macOS

```sh
swiftc -warnings-as-errors Sejf/Vault.swift Sejf/Secret.swift Tests/main.swift -o /tmp/sejf-s1-tests && /tmp/sejf-s1-tests; rm -f /tmp/sejf-s1-tests
```

Testy obejmują szyfrowanie i odczyt plików, duplikaty, konflikt nazw, uszkodzone dane, uszkodzone elementy obok poprawnych, limit rozmiaru notatek, anulowanie, notatki oraz PIN i hasło sejfu.

## Autor i licencja

Maciej Malinowski - [webglobe.pl](https://webglobe.pl) · [PolyForm Noncommercial 1.0.0](LICENSE)

Możesz używać, czytać i zmieniać kod w celach niekomercyjnych. Użycie komercyjne, w tym sprzedaż aplikacji lub opartych na niej produktów, wymaga osobnej zgody autora.
