# Sejf S1

Prototyp lokalnego sejfu na iPhone’a z iOS 17 lub nowszym. Bez konta w aplikacji, serwera i abonamentu. Wersja do testów na kopiach danych. Nie przeszła jeszcze testów na iPhonie ani audytu bezpieczeństwa.

## Instalacja na własnym iPhonie

1. Na Macu z pełnym Xcode otwórz `SejfS1.xcodeproj`. W ustawieniach Xcode dodaj konto Apple.
2. W zakładce Signing & Capabilities wybierz Personal Team i unikalny Bundle Identifier. Zachowaj te ustawienia przy kolejnych instalacjach.
3. Podłącz iPhone’a z ustawionym kodem, wybierz go w Xcode i uruchom projekt przez Run. Włącz tryb deweloperski, jeśli iOS o to poprosi.
4. Darmowy profil wygasa po 7 dniach. Uruchom ponownie z Xcode bez usuwania aplikacji. [Warunki Apple](https://developer.apple.com/support/compare-memberships/).

## Jak korzystać

Wybierz „Przenieś do sejfu”, wskaż plik i potwierdź „Przenieś”. Sejf zapisuje zaszyfrowany plik, sprawdza jego zawartość i przed przeniesieniem do kosza sprawdza, czy od porównania zmienił się oryginał lub zaszyfrowana kopia. Jeśli dostawca plików odmówi operacji, sprawdź komunikat i oryginał w Plikach. Opcja „Tylko skopiuj” pozostawia oryginał na miejscu.

Usunięcie z iCloud Drive obejmuje wszystkie zsynchronizowane urządzenia. Plik może pozostać widoczny w Ostatnio usuniętych. [Informacje Apple](https://support.apple.com/pl-pl/104953). Zachowaj osobną bezpieczną kopię.

Ponowne dodanie identycznej zawartości wykorzystuje istniejący wpis, także pod inną nazwą. Jeśli nazwa jest już zajęta przez inny plik, zmień ją przed importem. Sejf nie usuwa automatycznie wcześniej utworzonych duplikatów.

Stuknij nazwę, aby otworzyć podgląd Quick Look. Obsługiwane formaty zależą od iOS. Menu „…” umożliwia eksport lub usunięcie wpisu. Podgląd i eksport wymagają miejsca na odszyfrowaną kopię w prywatnym katalogu tymczasowym aplikacji. Sejf usuwa ją po zamknięciu podglądu, zakończeniu eksportu, zablokowaniu lub przy kolejnym uruchomieniu po awarii. Wyeksportowany plik pozostaje poza ochroną sejfu.

Rozmiar pliku zależy od wolnego miejsca. Podczas importu pozostaw aplikację na ekranie. Do końca sprawdzania kopii możesz anulować import. Po przekazaniu operacji do kosza systemowego nie można jej już anulować w sejfie. Podczas oczekiwania na iOS możesz otworzyć zapisaną kopię.

## Ochrona i ograniczenia

CryptoKit szyfruje nazwy i zawartość przez AES-GCM z losowym kluczem 256-bitowym. Nowe pliki są przetwarzane w blokach po 1 MiB. Sejf sprawdza długość pliku i kolejność bloków. Starsze kopie pozostają czytelne, ale poprzednia wersja aplikacji nie otworzy nowych plików. Widoczne mogą pozostać rozmiary, liczba plików i daty. Klucz w pęku kluczy jest przypisany do urządzenia. Każdy, kto zna kod iPhone’a, może odblokować sejf. Aplikacja blokuje się po przejściu w tło lub ręcznie.

Katalog sejfu jest wyłączony z kopii zapasowej. Utrata urządzenia, usunięcie aplikacji albo wyłączenie kodu może oznaczać trwałą utratę plików. Brak odzyskiwania klucza. Zachowaj osobną bezpieczną kopię. Uszkodzenie nagłówka jednego pliku może uniemożliwić wyświetlenie listy.

## Testy na macOS

```sh
swiftc Sejf/Vault.swift Tests/main.swift -o /tmp/sejf-s1-tests && /tmp/sejf-s1-tests
```

Na urządzeniu sprawdź anulowanie Face ID, powrót z tła, import i eksport dokumentu testowego, zgodność bajtów oraz dostęp po kolejnym uruchomieniu z Xcode.

## Autor i licencja

Maciej Malinowski - webglobe.pl · [Licencja MIT](LICENSE)
