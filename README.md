# Sejf S1

Prototyp lokalnego sejfu na iPhone’a z iOS 17 lub nowszym. Bez konta w aplikacji, serwera i abonamentu. Wersja do testów na kopiach danych. Nie przeszła jeszcze testów na iPhonie ani audytu bezpieczeństwa.

## Instalacja na własnym iPhonie

1. Na Macu z pełnym Xcode otwórz `SejfS1.xcodeproj`. W ustawieniach Xcode dodaj konto Apple.
2. W zakładce Signing & Capabilities wybierz Personal Team i unikalny Bundle Identifier. Zachowaj te ustawienia przy kolejnych instalacjach.
3. Podłącz iPhone’a z ustawionym kodem, wybierz go w Xcode i uruchom projekt przez Run. Włącz tryb deweloperski, jeśli iOS o to poprosi.
4. Darmowy profil wygasa po 7 dniach. Uruchom ponownie z Xcode bez usuwania aplikacji. [Warunki Apple](https://developer.apple.com/support/compare-memberships/).

## Jak korzystać

Odblokuj sejf i wybierz „Dodaj plik”. Rozmiar pliku zależy od wolnego miejsca. Podczas importu pozostaw aplikację na ekranie. Po zablokowaniu sejfu trwająca operacja zostanie przerwana. Sejf sprawdza zapisaną kopię przez odszyfrowanie i porównanie bajtów. Oryginał pozostaje w dotychczasowym miejscu, również w chmurze, jeśli go tam przechowujesz. Stuknij nazwę, żeby wyeksportować jawną kopię lub usunąć wpis. Eksport wymaga miejsca na tymczasową odszyfrowaną kopię i plik docelowy. Aplikacja usuwa tymczasową kopię po zamknięciu eksportu lub przy kolejnym uruchomieniu. Plik docelowy pozostaje poza ochroną sejfu.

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
