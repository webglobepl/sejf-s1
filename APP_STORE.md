# Publikacja w App Store jako aplikacja niepubliczna

Instrukcja i gotowe teksty do App Store Connect. Aplikacja niepubliczna (Unlisted App Distribution) przechodzi zwykły przegląd Apple, ale nie pojawia się w wyszukiwarce. Instaluje się ją z linku.

## Najpierw przeczytaj: dane w obecnej wersji

Obecna wersja jest podpisana darmowym zespołem (Personal Team). Po dołączeniu do płatnego programu Apple aplikacja będzie podpisywana innym zespołem z innym identyfikatorem. Klucz sejfu jest zapisany w pęku kluczy pod identyfikatorem starego zespołu, więc **wersja z App Store nie odczyta danych z obecnej wersji**. Pliki pozostaną na telefonie, ale sejf się nie otworzy.

Przed instalacją wersji z App Store:

1. W obecnej wersji wyeksportuj każdy plik przez menu „…” → „Eksportuj bez szyfrowania”.
2. Skopiuj treść notatek, np. do innej bezpiecznej aplikacji. Notatki nie mają eksportu.
3. Usuń obecną wersję aplikacji.
4. Zainstaluj wersję z App Store i dodaj pliki ponownie.

## Wymagania

- Płatne członkostwo w Apple Developer Program (99 USD rocznie). Darmowe konto nie pozwala wysłać aplikacji do App Store.
- Unikalna nazwa w App Store. Jeśli „Sejf S1” jest zajęta, użyj np. „Sejf S1 – pliki i notatki”.
- Bundle ID zarejestrowany w płatnym zespole. Jeśli `pl.webglobe.SejfS1` okaże się niedostępny, ustaw inny, np. `pl.webglobe.sejf`.

## Co jest gotowe w projekcie

- Wersja 1.0, build 1, iOS 17 lub nowszy, tylko iPhone.
- Ikona 1024 × 1024 bez przezroczystości.
- `Sejf/PrivacyInfo.xcprivacy`: brak śledzenia i zbierania danych. Deklaracja odczytu metadanych plików: `C617.1` dla plików w kontenerze aplikacji, `3B52.1` dla plików wskazanych przez użytkownika.
- Opis Face ID po angielsku i polsku. Interfejs po angielsku i polsku.
- Kategoria Productivity i informacja o prawach autorskich w `Info.plist`.
- Konfiguracja Release z symbolami dSYM do raportów awarii. `xcodebuild archive` w konfiguracji Release kończy się sukcesem bez podpisu.
- Polityka prywatności: [`PRIVACY.md`](PRIVACY.md).

## Kroki

1. Dołącz do Apple Developer Program na [developer.apple.com/programs](https://developer.apple.com/programs/).
2. W Xcode, w **Signing & Capabilities**, wybierz płatny zespół (bez dopisku „Personal Team”).
3. W [App Store Connect](https://appstoreconnect.apple.com) utwórz aplikację: platforma iOS, język główny polski, Bundle ID jak w Xcode, SKU np. `sejf-s1`.
4. W Xcode wybierz **Any iOS Device**, potem **Product → Archive** i **Distribute App → App Store Connect**.
5. Uzupełnij metadane, prywatność, ocenę wiekową, zgodność eksportową i zrzuty ekranu według sekcji poniżej.
6. Ustaw cenę „Bezpłatna” i dostępność w wybranych krajach.
7. Wyślij aplikację do przeglądu.
8. Wypełnij [formularz Unlisted App Distribution](https://developer.apple.com/contact/request/unlisted-app/). Można to zrobić przed zatwierdzeniem aplikacji lub po nim. Formularz może wysłać tylko właściciel konta.
9. Po zgodzie Apple w App Store Connect pojawi się link do aplikacji. Zainstaluj ją z linku.

## Uwaga o dystrybucji niepublicznej

Apple podaje jako przykłady aplikacje dla konkretnych organizacji, wydarzeń, badań lub narzędzia dla pracowników. Odrzuca wersje beta i przedpremierowe. Prośba o aplikację tylko na własny użytek może zostać odrzucona. W formularzu opisz rzeczywistą grupę odbiorców. Jeśli Apple odmówi, aplikację można opublikować publicznie albo zostać przy instalacji z Xcode.

## Teksty do App Store Connect

Limity: nazwa i podtytuł do 30 znaków, tekst promocyjny do 170, słowa kluczowe do 100, opis do 4000.

### Polski (język główny)

**Nazwa:** Sejf S1

**Podtytuł:** Szyfrowane pliki i notatki

**Tekst promocyjny:**
Przechowuj pliki i notatki w zaszyfrowanym sejfie na iPhonie. Bez konta, chmury i abonamentu.

**Słowa kluczowe:**
sejf,szyfrowanie,pliki,notatki,prywatność,offline,AES,Face ID,zabezpieczenie,dokumenty

**Opis:**
```
Sejf S1 to prosty, lokalny sejf na pliki i notatki. Wszystko zostaje na Twoim iPhonie, zaszyfrowane kluczem, który nie opuszcza urządzenia.

• Szyfrowanie AES-GCM nazw plików, zawartości oraz notatek
• Odblokowanie przez Face ID, Touch ID lub kod iPhone’a
• Przeniesienie pliku do sejfu: oryginał trafia do kosza dopiero po sprawdzeniu zaszyfrowanej kopii
• „Tylko skopiuj”, gdy chcesz zachować oryginał
• Dodawanie plików z aplikacji Pliki i innych aplikacji przez „Udostępnij”
• Podgląd plików bez wyjmowania ich z sejfu i eksport, gdy jest potrzebny
• Szyfrowane notatki z automatycznym zapisem
• Automatyczna blokada po przejściu aplikacji w tło
• Bez konta, internetu, reklam i śledzenia

Ważne: sejf nie ma kopii zapasowej ani odzyskiwania klucza. Usunięcie aplikacji lub wyłączenie kodu iPhone’a oznacza utratę zawartości. Zachowaj osobną kopię ważnych plików.
```

### English

**Name:** Sejf S1

**Subtitle:** Encrypted files and notes

**Promotional text:**
Keep files and notes in an encrypted vault on your iPhone. No account, no cloud, no subscription.

**Keywords:**
vault,encryption,encrypted,files,notes,private,secure,offline,AES,Face ID,locker,documents

**Description:**
```
Sejf S1 is a simple, local vault for files and notes. Everything stays on your iPhone, encrypted with a key that never leaves the device.

• AES-GCM encryption of file names, file contents and notes
• Unlock with Face ID, Touch ID or your iPhone passcode
• Move a file to the vault: the original goes to the trash only after the encrypted copy is verified
• “Copy only” when you want to keep the original
• Add files from the Files app and other apps with “Share”
• Preview files without taking them out of the vault, and export when you need to
• Encrypted notes that save automatically
• Locks automatically when the app goes to the background
• No account, no internet, no ads, no tracking

Important: the vault has no backup and no key recovery. Deleting the app or turning off the iPhone passcode erases its contents. Keep a separate copy of important files.
```

### Adresy

- Polityka prywatności: https://github.com/webglobepl/sejf-s1/blob/main/PRIVACY.md
- Wsparcie: https://github.com/webglobepl/sejf-s1/issues
- Strona marketingowa (opcjonalnie): https://github.com/webglobepl/sejf-s1
- Prawa autorskie: 2026 Maciej Malinowski

## Prywatność w App Store Connect

- Zbieranie danych: **Nie, nie zbieramy danych z tej aplikacji** (Data Not Collected).
- Śledzenie: brak.

## Ocena wiekowa

Na wszystkie pytania odpowiedz „Brak” lub „Nie”. Aplikacja nie ma treści dla dorosłych, czatu, treści publikowanych przez użytkowników ani dostępu do internetu. Oczekiwany wynik: najniższa kategoria wiekowa.

## Zgodność eksportowa (szyfrowanie)

Sejf S1 szyfruje dane lokalnie przez CryptoKit, czyli szyfrowanie wbudowane w iOS. Nie ma własnej implementacji szyfrowania ani połączeń sieciowych. Według [dokumentacji Apple](https://developer.apple.com/documentation/security/complying-with-encryption-export-regulations) szyfrowanie wbudowane w system jest zwykle zwolnione z obowiązku przesyłania dokumentacji eksportowej. Apple zaznacza też, że przy zwolnionym szyfrowaniu może być wymagany roczny raport samoklasyfikacji dla rządu USA.

Klucz `ITSAppUsesNonExemptEncryption` celowo nie jest ustawiony w `Info.plist`. App Store Connect zapyta o szyfrowanie przy każdym buildzie. To deklaracja prawna, którą składa właściciel konta. Gdy ją potwierdzisz, możesz dodać ten klucz z wartością `NO`, aby pytanie nie wracało.

## Notatka dla zespołu przeglądu (App Review)

```
Sejf S1 is a local encrypted vault for files and notes. There is no account or sign-in, and the app makes no network connections.

How to test:
1. Tap "Unlock" and authenticate with Face ID or the device passcode. The device must have a passcode set.
2. Tap "Move to Vault" and pick any file in Files. Choose "Copy only" to keep the original, or "Move": after the encrypted copy is verified, the original is moved to the trash.
3. Tap a file to preview it. Use the "…" menu to export or remove it.
4. Tap "New note" to create an encrypted note. Notes save automatically. Swipe left to delete.
5. In the Files app, choose Share → Sejf S1 to add a file from outside the app.
6. The vault locks automatically when the app goes to the background.

Encryption: AES-GCM via Apple CryptoKit, used only to protect data stored on the device.
```

## Zrzuty ekranu

App Store wymaga zrzutów dla dużego ekranu iPhone’a: 6,9" (1320 × 2868 lub 1290 × 2796 px) albo 6,5" (1242 × 2688 lub 1284 × 2778 px). Zrzuty z iPhone’a 15 (1179 × 2556 px) nie mają wymaganego rozmiaru.

Najprościej zrobić je w symulatorze iPhone’a 17 Pro Max: Xcode → Settings → Components → pobierz iOS Simulator, uruchom aplikację i zapisz zrzut przez **File → Save Screen** (⌘S). Proponowane ekrany: ekran odblokowania z logo, lista plików, podgląd pliku, notatka, potwierdzenie przeniesienia. Na zrzutach używaj przykładowych plików, nie prywatnych.

## Przed każdą kolejną wersją

1. Zwiększ `CURRENT_PROJECT_VERSION` (build) i w razie potrzeby `MARKETING_VERSION`.
2. Uruchom testy z README.
3. Product → Archive → Distribute App.
