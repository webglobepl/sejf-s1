# Publikacja w Google Play

Instrukcja i gotowe teksty do Google Play Console dla wersji na Androida (`android/`).

## Najpierw przeczytaj: klucz podpisu i dane

Google Play podpisuje aplikację swoim kluczem (Play App Signing). Jeśli zostawisz klucz wygenerowany przez Google, wersja ze sklepu będzie miała inny podpis niż APK z GitHuba. Android nie zainstaluje jej jako aktualizacji. Trzeba będzie usunąć wersję z GitHuba, a usunięcie aplikacji kasuje zawartość sejfu.

Dlatego przy pierwszym wydaniu wybierz **własny klucz podpisu aplikacji** (krok 5 poniżej). Wtedy wersja ze sklepu zaktualizuje APK z GitHuba bez utraty danych.

Jeśli wybierzesz klucz Google, przed instalacją wersji ze sklepu wyeksportuj pliki (menu „…” → „Eksportuj bez szyfrowania”) i skopiuj treść notatek.

**Przejście z APK z GitHuba:** wariant ze sklepu nie zna aplikacji ukrytych w profilu Sejfu. Przed przejściem trzeba je przywrócić w Sejfie. Oba warianty wydawaj zawsze z tym samym `versionCode`, a GitHub nie później niż Google Play. Inaczej sklep może zaproponować użytkownikowi APK z GitHuba aktualizację do wariantu bez tych funkcji.

## Wymagania

- Konto w [Google Play Console](https://play.google.com/console): jednorazowo 25 USD i weryfikacja tożsamości.
- **Konto osobiste:** przed publikacją dla wszystkich Google wymaga testu zamkniętego z co najmniej 12 testerami, którzy są zapisani do testu przez 14 dni z rzędu. Dopiero potem można złożyć wniosek o dostęp do wersji produkcyjnej.
- **Konto organizacji** (np. firma webglobe.pl): bez wymogu testu z 12 testerami, ale potrzebny jest numer D-U-N-S firmy. Jest bezpłatny, a jego uzyskanie trwa zwykle kilka dni roboczych.
- Telefon testowy z Androidem 11 lub nowszym i ustawioną blokadą ekranu.

## Co jest gotowe w projekcie

- Identyfikator aplikacji `pl.webglobe.sejf`, wersja 1.1.0 (`versionCode` 5), Android 11 lub nowszy (`minSdk` 30), `targetSdk` 36.
- Wariant `play` (`android/app/src/play`): bez ukrywania aplikacji w profilu służbowym i bez ikony w przebraniu. Pełny wariant `full` (`android/app/src/full`) jest na GitHubie. Do Google Play wgrywaj tylko `play`.
- Uprawnienia: `USE_BIOMETRIC`, `HIDE_OVERLAY_WINDOWS` (ukrywanie nakładek innych aplikacji nad sejfem), `REQUEST_DELETE_PACKAGES` (propozycja odinstalowania samego Sejfu po „Usuń Sejf i aplikację”) oraz `USE_FINGERPRINT` i wewnętrzne uprawnienie odbiornika, które dodają biblioteki AndroidX. Wszystkie są zwykłe i nie wymagają deklaracji w Play Console. Aplikacja nie ma uprawnienia do internetu.
- Kopia zapasowa wyłączona (`allowBackup="false"`, reguły `data_extraction_rules.xml`).
- Interfejs po angielsku i polsku. Domyślnie tryb ciemny.
- Grafiki w [`android/play/`](android/play):
  - `icon-512.png`: ikona 512 × 512,
  - `feature-pl.png`, `feature-en.png`: grafika promocyjna 1024 × 500,
  - `screenshots/pl/`, `screenshots/en/`: po 6 zrzutów ekranu telefonu, 1350 × 2400, na przykładowych danych.
- Polityka prywatności: [`PRIVACY.md`](PRIVACY.md), obejmuje iPhone’a i Androida.

## Budowanie pakietu AAB

Google Play przyjmuje pakiet `.aab`, nie APK. Klucz jest poza repozytorium: `~/.android-keys/sejf-s1-release.jks`, alias `sejf-s1`, hasło w `~/.android-keys/sejf-s1-release.pass`.

```sh
cd android
K=~/.android-keys; P=$(cat $K/sejf-s1-release.pass)
./gradlew bundlePlayRelease \
  -Pandroid.injected.signing.store.file=$K/sejf-s1-release.jks \
  -Pandroid.injected.signing.store.password="$P" \
  -Pandroid.injected.signing.key.alias=sejf-s1 \
  -Pandroid.injected.signing.key.password="$P"
```

Wynik: `android/app/build/outputs/bundle/playRelease/app-play-release.aab`.

Odcisk SHA-256 certyfikatu: `4F:49:1A:E6:8B:7C:62:A6:2D:06:14:EA:35:32:54:6D:13:2A:C2:B3:C6:C6:28:2F:E7:97:EA:16:44:FA:07:09`

Zrób kopię zapasową pliku `.jks` i hasła w bezpiecznym miejscu. Bez nich nie wydasz aktualizacji APK na GitHubie. Klucz przesyłania (upload key) w Google Play da się zresetować przez pomoc Google, ale klucza APK z GitHuba już nie.

## Kroki

1. Załóż konto w Play Console i przejdź weryfikację tożsamości.
2. **Utwórz aplikację:** nazwa „Sejf S1”, język domyślny polski (pl-PL), typ „Aplikacja”, „Bezpłatna”. Zaakceptuj oświadczenia.
3. Wypełnij sekcję **Zawartość aplikacji** według odpowiedzi poniżej.
4. Wypełnij **Główną stronę aplikacji** (teksty i grafiki poniżej). Dodaj tłumaczenie angielskie (en-US).
5. **Pierwsze wydanie:** Testy → Test wewnętrzny → Utwórz wersję. Przy podpisywaniu aplikacji wybierz zmianę klucza i opcję użycia własnego klucza z magazynu Java (Java KeyStore). Play Console poda plik `pepk.jar` i gotowe polecenie. Wpisz w nim `~/.android-keys/sejf-s1-release.jks` i alias `sejf-s1`, a wygenerowany plik ZIP prześlij w konsoli. Potem wgraj `app-play-release.aab`.
6. Zainstaluj wersję z testu wewnętrznego na swoim telefonie i sprawdź odblokowanie, dodanie pliku, podgląd i notatki.
7. **Konto osobiste:** Testy → Test zamknięty. Dodaj co najmniej 12 testerów (listę adresów Gmail) i wyślij im link. Po 14 dniach złóż wniosek o dostęp do wersji produkcyjnej.
   **Konto organizacji:** przejdź od razu do kroku 8.
8. Produkcja → Utwórz wersję → wybierz pakiet z testu → ustaw kraje → wyślij do sprawdzenia.

## Teksty do Google Play

Limity: nazwa do 30 znaków, krótki opis do 80, pełny opis do 4000.

### Polski (język domyślny)

**Nazwa:** Sejf S1

**Krótki opis:**
Szyfrowany sejf na pliki i notatki. Bez konta, chmury i reklam.

**Pełny opis:**
```
Sejf S1 to prosty, lokalny sejf na pliki i notatki. Wszystko zostaje na Twoim telefonie, zaszyfrowane kluczem, który nie opuszcza urządzenia.

• Szyfrowanie AES-GCM nazw plików, zawartości oraz notatek
• Odblokowanie odciskiem palca, rozpoznawaniem twarzy lub blokadą ekranu (PIN, wzór, hasło)
• Przeniesienie pliku do sejfu: oryginał jest usuwany dopiero po sprawdzeniu zaszyfrowanej kopii
• „Tylko skopiuj”, gdy chcesz zachować oryginał
• Dodawanie plików z innych aplikacji przez „Udostępnij”
• Podgląd zdjęć, plików PDF i tekstu bez wyjmowania ich z sejfu oraz eksport, gdy jest potrzebny
• Szyfrowane notatki z automatycznym zapisem
• Opcjonalny własny PIN lub hasło sejfu
• Automatyczna blokada po przejściu aplikacji w tło, ukryta zawartość na liście ostatnich aplikacji
• Tryb ciemny i jasny
• Bez konta, internetu, reklam i śledzenia

Ważne: sejf nie ma kopii zapasowej ani odzyskiwania klucza. Odinstalowanie aplikacji, wyczyszczenie jej danych lub wyłączenie blokady ekranu oznacza utratę zawartości. Zachowaj osobną kopię ważnych plików.

Kod źródłowy: https://github.com/webglobepl/sejf-s1
```

### English (en-US)

**Name:** Sejf S1

**Short description:**
Encrypted vault for files and notes. No account, no cloud, no ads.

**Full description:**
```
Sejf S1 is a simple, local vault for files and notes. Everything stays on your phone, encrypted with a key that never leaves the device.

• AES-GCM encryption of file names, file contents and notes
• Unlock with fingerprint, face unlock or your screen lock (PIN, pattern, password)
• Move a file to the vault: the original is deleted only after the encrypted copy is verified
• “Copy only” when you want to keep the original
• Add files from other apps with “Share”
• Preview photos, PDF files and text without taking them out of the vault, and export when you need to
• Encrypted notes that save automatically
• Optional vault PIN or password
• Locks automatically when the app goes to the background, and hides its contents in recent apps
• Dark and light mode
• No account, no internet, no ads, no tracking

Important: the vault has no backup and no key recovery. Uninstalling the app, clearing its data or removing the screen lock erases its contents. Keep a separate copy of important files.

Source code: https://github.com/webglobepl/sejf-s1
```

### Kategoria i kontakt

- Kategoria: **Produktywność** (Productivity). Tagi: bezpieczeństwo, pliki, notatki.
- Adres e-mail: wymagany i widoczny publicznie w sklepie. Wpisz adres, który ma być widoczny.
- Strona: https://github.com/webglobepl/sejf-s1
- Polityka prywatności: https://github.com/webglobepl/sejf-s1/blob/main/PRIVACY.md

### Grafiki

| Pole w Play Console | Plik |
| --- | --- |
| Ikona aplikacji | `android/play/icon-512.png` |
| Grafika (polski) | `android/play/feature-pl.png` |
| Grafika (English) | `android/play/feature-en.png` |
| Zrzuty ekranu telefonu (polski) | `android/play/screenshots/pl/1-…6-*.png` |
| Zrzuty ekranu telefonu (English) | `android/play/screenshots/en/1-…6-*.png` |

Zrzuty pochodzą z emulatora (Android 15) i mają przykładowe dane. Google Play wymaga od 2 do 8 zrzutów telefonu. Proporcje muszą wynosić 9:16, dlatego zrzuty mają czarne marginesy po bokach (1350 × 2400).

## Zawartość aplikacji (App content)

- **Polityka prywatności:** link powyżej.
- **Reklamy:** nie, aplikacja nie zawiera reklam.
- **Dane logowania (dawniej Dostęp do aplikacji):** „Tak”, bo aplikacja używa uwierzytelniania biometrycznego. Login i hasło zostają puste. W instrukcji (do 500 znaków) wpisz skrót sekcji „Notatka dla zespołu przeglądu”.
- **Klasyfikacja treści:** kategoria „Wszystkie inne typy aplikacji”. Na pytania o przemoc, treści seksualne, wulgarny język, substancje i hazard odpowiedz „Nie”. Interakcje użytkowników: brak. Udostępnianie lokalizacji: nie. Zakupy cyfrowe: nie. Oczekiwany wynik: najniższa kategoria (np. PEGI 3).
- **Grupa docelowa:** 18 lat i więcej. Aplikacja nie jest skierowana do dzieci.
- **Aplikacja z wiadomościami:** nie.
- **Funkcje finansowe, zdrowie, aplikacja rządowa:** nie dotyczy.
- **Identyfikator wyświetlania reklam:** aplikacja nie używa identyfikatora wyświetlania reklam.

## Bezpieczeństwo danych (Data safety)

- Czy aplikacja zbiera lub udostępnia któryś z wymaganych typów danych użytkownika? **Nie.**
- Wynik w sklepie: „Brak udostępniania danych” i „Brak zbierania danych”.

Uzasadnienie: aplikacja nie ma uprawnienia do internetu ani zewnętrznych bibliotek analitycznych. Pliki i notatki są szyfrowane i zostają na urządzeniu. Według zasad Google dane przetwarzane wyłącznie na urządzeniu i niewysyłane poza nie nie są „zbierane”.

## Szyfrowanie

Aplikacja szyfruje dane lokalnie standardowym AES-GCM z bibliotek systemu Android (`javax.crypto`, Android Keystore). Nie ma własnej implementacji algorytmów ani połączeń sieciowych. Play Console nie ma osobnego formularza zgodności eksportowej, ale publikując aplikację, potwierdzasz zgodność z przepisami eksportowymi USA. Szyfrowanie wyłącznie do ochrony danych na urządzeniu zwykle podlega uproszczonym zasadom dla oprogramowania masowego. W razie wątpliwości sprawdź to sam, bo to deklaracja prawna właściciela konta.

## Notatka dla zespołu przeglądu

```
Sejf S1 is a local encrypted vault for files and notes. There is no account or sign-in, and the app has no internet permission.

How to test:
1. The device must have a screen lock (PIN, pattern or password).
2. Tap "Unlock" and authenticate with biometrics or the screen lock.
3. Tap "Move to Vault", choose File or Gallery and pick any file. Choose "Copy only" to keep the original, or "Move": after the encrypted copy is verified, the original is deleted.
4. Tap a file to preview it (images, PDF, text). Use the "…" menu to export or remove it.
5. Tap "New note" to create an encrypted note. Notes save automatically. Swipe left to delete.
6. Optional: the gear icon opens Settings, where you can add a vault PIN or password. It is off by default.
7. From another app, choose Share → Sejf S1 to add a file.
8. The vault locks automatically when the app goes to the background.

Encryption: AES-GCM with the Android platform crypto APIs and Android Keystore, used only to protect data stored on the device.
```

## Weryfikacja deweloperów Androida

Google zapowiedziało obowiązkową weryfikację tożsamości deweloperów także dla aplikacji instalowanych spoza Google Play. Konto w Play Console z przejściem weryfikacji spełnia ten wymóg. Sprawdź aktualne zasady i terminy na stronie Google dla deweloperów.

## Przed każdą kolejną wersją

1. W `android/app/build.gradle.kts` zwiększ `versionCode` o 1 i w razie potrzeby zmień `versionName`.
2. Uruchom testy: `cd android && ./gradlew testFullDebugUnitTest testPlayDebugUnitTest`.
3. Zbuduj pakiet poleceniem z sekcji „Budowanie pakietu AAB” i wgraj go w Play Console.
4. Jeśli publikujesz też APK na GitHubie, zbuduj `assembleFullRelease` tym samym kluczem i dodaj go do nowego wydania.
