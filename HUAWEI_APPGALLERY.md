# Publikacja w Huawei AppGallery

Instrukcja do AppGallery Connect dla wersji na Androida (`android/`). Teksty sklepu są te same co w [`PLAY_STORE.md`](PLAY_STORE.md).

## Na jakich telefonach działa

- Telefony Huawei i Honor z EMUI oraz HarmonyOS 2–4: tak. Aplikacja nie korzysta z usług Google (Google Play Services), a odblokowanie używa standardowego mechanizmu Androida.
- HarmonyOS NEXT (HarmonyOS 5 i nowsze): nie. Ten system nie uruchamia aplikacji na Androida. Potrzebna byłaby osobna aplikacja napisana w ArkTS.
- Na telefonie Huawei aplikacji nie testowano. Przed publikacją zainstaluj APK na własnym telefonie albo skorzystaj z testów w AppGallery Connect.

## Najpierw przeczytaj: podpis

Wgrywaj APK podpisany własnym kluczem (`~/.android-keys/sejf-s1-release.jks`) i **nie włączaj podpisywania przez Huawei (App Signing)**. Wtedy wersja z AppGallery ma ten sam podpis co APK z GitHuba i z Google Play (jeśli tam też użyjesz własnego klucza). Aktualizuje się bez utraty danych sejfu. Inny podpis oznacza konieczność odinstalowania aplikacji, a to kasuje zawartość sejfu.

## Wymagania

- Konto na [HUAWEI Developers](https://developer.huawei.com/consumer/en/) z weryfikacją tożsamości. Rejestracja jest bezpłatna.
  - Konto osobiste spoza Chin: zdjęcie dokumentu tożsamości i drugi dokument, według formularza (np. karta bankowa). Weryfikacja trwa zwykle 1–3 dni robocze.
  - Konto firmowe: dane i dokumenty firmy.
- Bez wymogu testerów i okresu testowego.

## Co jest gotowe

- APK: najnowszy plik z [Releases](https://github.com/webglobepl/sejf-s1/releases), np. `SejfS1-1.0.1.apk`. Identyfikator `pl.webglobe.sejf`, Android 11 lub nowszy. AppGallery przyjmuje zwykły APK, AAB nie jest potrzebny.
- Grafiki w [`android/appgallery/`](android/appgallery):
  - `icon-216.png`: ikona 216 × 216,
  - `screenshots/pl/`, `screenshots/en/`: po 6 zrzutów telefonu, 1080 × 1920 (9:16), PNG poniżej 2 MB.
- Grafika 1024 × 500 i ikona 512 × 512 z [`android/play/`](android/play), gdyby konsola o nie poprosiła.
- Polityka prywatności: https://github.com/webglobepl/sejf-s1/blob/main/PRIVACY.md

Wymagania co do grafik pochodzą z opisów dokumentacji Huawei (zrzuty: od 3 do 8, 9:16 lub 16:9, boki od 320 do 3840 px, PNG/JPG do 2 MB; ikona 216 × 216). Oficjalna strona dokumentacji nie dała się odczytać automatycznie. AppGallery Connect pokazuje aktualne wymagania przy wgrywaniu, więc sprawdź je tam.

## Kroki

1. Zarejestruj się na HUAWEI Developers i przejdź weryfikację tożsamości.
2. Otwórz [AppGallery Connect](https://developer.huawei.com/consumer/en/service/josp/agc/index.html) → **Moje aplikacje** → **Nowa aplikacja**. Platforma: Android, urządzenie: telefon, kategoria: Aplikacja, język domyślny: polski.
3. **Informacje o aplikacji:**
   - nazwa: Sejf S1,
   - krótki opis (Brief introduction) i opis: teksty z `PLAY_STORE.md`, sekcje „Krótki opis” i „Pełny opis”,
   - kategoria: Narzędzia lub Produktywność,
   - ikona i zrzuty z `android/appgallery/`.
   Dodaj język angielski i wklej teksty angielskie oraz zrzuty z `screenshots/en/`.
4. **Wersja → Informacje o wersji:**
   - wgraj APK,
   - kraje i regiony: wszystkie oprócz Chin kontynentalnych (tam wymagany jest chiński certyfikat praw autorskich do oprogramowania),
   - cena: bezpłatna,
   - ocena wiekowa: wypełnij kwestionariusz („nie” na pytania o przemoc, treści dla dorosłych, hazard, czat i zakupy). Oczekiwany wynik: 3+,
   - polityka prywatności: link powyżej,
   - podpisywanie przez Huawei (App Signing): wyłączone.
5. Wpisz notatkę dla recenzentów z sekcji poniżej.
6. Wyślij do sprawdzenia. Recenzja trwa zwykle kilka dni roboczych.

## Notatka dla recenzentów

```
Sejf S1 is a local encrypted vault for files and notes. There is no account or sign-in, and the app has no internet permission. It does not use HMS or Google Mobile Services.

How to test:
1. The device must have a screen lock (PIN, pattern or password).
2. Tap "Unlock" and authenticate with biometrics or the screen lock.
3. Tap "Move to Vault" and pick any file. Choose "Copy only" to keep the original, or "Move": after the encrypted copy is verified, the original is deleted.
4. Tap a file to preview it (images, PDF, text). Use the "…" menu to export or remove it.
5. Tap "New note" to create an encrypted note. Notes save automatically. Swipe left to delete.
6. Optional: the gear icon opens Settings, where you can add a vault PIN or password. It is off by default.
7. The vault locks automatically when the app goes to the background.
```

## Prywatność

Aplikacja nie zbiera, nie wysyła i nie udostępnia żadnych danych. Nie ma uprawnienia do internetu, analityki ani reklam. Jeśli formularz zapyta o zbierane dane osobowe, odpowiedz, że ich nie ma.

## Przed każdą kolejną wersją

1. W `android/app/build.gradle.kts` zwiększ `versionCode` o 1 i w razie potrzeby zmień `versionName`.
2. Uruchom testy i zbuduj podpisany APK (`assembleRelease` z kluczem, polecenie jak w `PLAY_STORE.md`, z `assembleRelease` zamiast `bundleRelease`).
3. Dodaj APK do nowego wydania na GitHubie i wgraj ten sam plik do AppGallery Connect.
