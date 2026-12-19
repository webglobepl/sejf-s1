# Sejf S1

Prototyp lokalnego sejfu na iPhone’a z iOS 17 lub nowszym. Bez konta w aplikacji, serwera i abonamentu. Wersja do testów na kopiach danych. Uruchamiana na iPhonie z Xcode. Nie przeszła audytu bezpieczeństwa.

## Instalacja na własnym iPhonie

1. Na Macu z pełnym Xcode otwórz `SejfS1.xcodeproj`. W ustawieniach Xcode dodaj konto Apple.
2. W zakładce Signing & Capabilities wybierz Personal Team i unikalny Bundle Identifier. Zachowaj te ustawienia przy kolejnych instalacjach.
3. Podłącz iPhone’a z ustawionym kodem, wybierz go w Xcode i uruchom projekt przez Run. Włącz tryb deweloperski, jeśli iOS o to poprosi.
4. Darmowy profil wygasa po 7 dniach. Uruchom ponownie z Xcode bez usuwania aplikacji. [Warunki Apple](https://developer.apple.com/support/compare-memberships/).

## Jak korzystać

Wybierz „Przenieś do sejfu”, wskaż plik i potwierdź „Przenieś”. Sejf zapisuje zaszyfrowany plik, sprawdza jego zawartość i przed przeniesieniem do kosza sprawdza, czy od porównania zmienił się oryginał lub zaszyfrowana kopia. Jeśli dostawca plików odmówi operacji, sprawdź komunikat i oryginał w Plikach. Opcja „Tylko skopiuj” pozostawia oryginał na miejscu.

Usunięcie z iCloud Drive obejmuje wszystkie zsynchronizowane urządzenia. Plik może pozostać widoczny w Ostatnio usuniętych. [Informacje Apple](https://support.apple.com/pl-pl/104953). Zachowaj osobną bezpieczną kopię.

Ponowne dodanie identycznej zawartości wykorzystuje istniejący wpis, także pod inną nazwą. Jeśli nazwa jest już zajęta przez inny plik, zmień ją przed importem. Sejf nie usuwa automatycznie wcześniej utworzonych duplikatów.

### Otwieranie z aplikacji Pliki i innych aplikacji

iOS nie pozwala dodać własnej pozycji „Do Sejfu” w menu kontekstowym Plików obok „Tagi”. Sejf S1 rejestruje się jako aplikacja, która może otworzyć dowolny plik. W Plikach wybierz „Udostępnij” lub „Otwórz w”, a potem „Sejf S1”. Odblokuj sejf i potwierdź import.

- Gdy iOS przekaże sam plik z prawem zapisu, Sejf oferuje „Przenieś” i „Tylko skopiuj”, tak jak przy „Przenieś do sejfu”.
- Gdy iOS przekaże kopię w folderze Inbox aplikacji lub dostęp tylko do odczytu, Sejf oferuje wyłącznie kopiowanie i ostrzega, że oryginał zostaje na miejscu. Kopię z Inbox Sejf usuwa po imporcie, anulowaniu lub zablokowaniu.
- Anulowanie zawsze pozostawia oryginał bez zmian. Identyczny plik nie tworzy duplikatu. Inny plik o zajętej nazwie zostaje na miejscu, a Sejf zgłasza konflikt.

### Notatki

Sekcja „Notatki” przechowuje tekst w sejfie. Tytuł i treść są szyfrowane AES-GCM tym samym kluczem co pliki. Każda notatka jest osobnym plikiem `.s1note`. Zmiany zapisują się automatycznie podczas pisania, po przejściu w tło i po stuknięciu „Gotowe”. Pustej notatki Sejf nie zapisuje. Aby usunąć notatkę, przesuń ją w lewo na liście i potwierdź.

Stuknij nazwę, aby otworzyć podgląd Quick Look. Obsługiwane formaty zależą od iOS. Menu „…” umożliwia eksport lub usunięcie wpisu. Podgląd i eksport wymagają miejsca na odszyfrowaną kopię w prywatnym katalogu tymczasowym aplikacji. Sejf usuwa ją po zamknięciu podglądu, zakończeniu eksportu, zablokowaniu lub przy kolejnym uruchomieniu po awarii. Wyeksportowany plik pozostaje poza ochroną sejfu.

Rozmiar pliku zależy od wolnego miejsca. Podczas importu pozostaw aplikację na ekranie. Do końca sprawdzania kopii możesz anulować import. Po przekazaniu operacji do kosza systemowego nie można jej już anulować w sejfie. Podczas oczekiwania na iOS możesz otworzyć zapisaną kopię.

## Ikona

Ikona aplikacji i logo na ekranie odblokowania to kłódka z katalogu `Sejf/Assets.xcassets` (`AppIcon` i `Logo`).

## Ochrona i ograniczenia

CryptoKit szyfruje nazwy i zawartość przez AES-GCM z losowym kluczem 256-bitowym. Nowe pliki są przetwarzane w blokach po 1 MiB. Sejf sprawdza długość pliku i kolejność bloków. Starsze kopie pozostają czytelne, ale poprzednia wersja aplikacji nie otworzy nowych plików. Widoczne mogą pozostać rozmiary, liczba plików i daty. Klucz w pęku kluczy jest przypisany do urządzenia. Każdy, kto zna kod iPhone’a, może odblokować sejf. Aplikacja blokuje się po przejściu w tło lub ręcznie.

Katalog sejfu jest wyłączony z kopii zapasowej. Utrata urządzenia, usunięcie aplikacji albo wyłączenie kodu może oznaczać trwałą utratę plików. Brak odzyskiwania klucza. Zachowaj osobną bezpieczną kopię. Uszkodzenie nagłówka jednego pliku może uniemożliwić wyświetlenie listy.

## Testy na macOS

```sh
swiftc -warnings-as-errors Sejf/Vault.swift Tests/main.swift -o /tmp/sejf-s1-tests && /tmp/sejf-s1-tests; rm -f /tmp/sejf-s1-tests
```

Testy obejmują też szyfrowanie, edycję i usuwanie notatek oraz odrzucenie notatki przy złym kluczu lub uszkodzeniu.

Na urządzeniu sprawdź anulowanie Face ID, notatki, „Otwórz w” → „Sejf S1”, powrót z tła, import i eksport dokumentu testowego, zgodność bajtów oraz dostęp po kolejnym uruchomieniu z Xcode.

## Autor i licencja

Maciej Malinowski - webglobe.pl · [Licencja MIT](LICENSE)
