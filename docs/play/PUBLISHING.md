# Google Play: Veröffentlichung von ZeitPlaner

Stand: Version 1.7.0 (versionCode 9), Paket `de.zeitplaner.app`, `compileSdk`/`targetSdk` 36 (Android 16).

Die Repository-Seite ist vorbereitet: signiertes AAB bauen, GitHub-Actions-Workflow für die Google-Play-Developer-API, Datenschutzerklärung, Store-Texte und Checkliste. **Die eigentliche Veröffentlichung ist ohne Google-Play-Console-Konto und Service-Account-Zugang nicht möglich.** Die folgenden einmaligen Schritte muss der Kontoinhaber ausführen. Keine Zugangsdaten oder Schlüssel dürfen in Dateien oder Commits landen.

**Play-Pflichten (Stand Dezember 2026):** Seit 31. August 2026 verlangt Google Play für neue Apps und Updates auf Smartphones/Tablets `targetSdk` 36 (Android 16); die Verlängerung bis 1. November 2026 ist abgelaufen. ZeitPlaner 1.7.0 baut daher mit `compileSdk`/`targetSdk` 36, AGP 8.9.1 und Gradle 8.11.1. Die 64-Bit-Bibliotheken sind auf 16-KB-Seitengrößen ausgerichtet (geprüft mit `zipalign -c -P 16` und ELF-`LOAD`-Alignment `0x4000`). Android 15/16-Verhaltensänderungen (z. B. Edge-to-Edge, Hintergrund- und Alarmregeln) wurden nur gebaut/unit-getestet, nicht auf einem Gerät oder Emulator geprüft.

## 1. Einmalige Einrichtung in Google Play

1. **Play Console** unter <https://play.google.com/console> mit einem Google-Konto erstellen (einmalige Gebühr, Identitätsprüfung).
2. **App anlegen:** Alle Apps → App erstellen. Name `ZeitPlaner`, Standardsprache Deutsch, App (kein Spiel), kostenlos, alle Erklärungen akzeptieren.
3. **Play App Signing** aktivieren: Der vorhandene Release-Key (`keystore/zeitplaner-release.jks`, Zertifikat `CN=ZeitPlaner, OU=Mobile, O=ZeitPlaner, C=DE`) wird als **Upload-Key** verwendet. Diesen Keystore und `keystore.properties` sicher aufbewahren; er ist für alle Updates nötig. Google erzeugt und verwahrt den App-Signing-Key.
4. **Erstes AAB manuell hochladen:** Die Google-Play-Developer-API kann keine neue App und kein allererstes Release anlegen. Deshalb zuerst lokal bauen:
   ```bash
   export JAVA_HOME=/pfad/zu/jdk-17
   export ANDROID_HOME=/pfad/zu/android-sdk
   ./scripts/build-play-bundle.sh
   ```
   Das erzeugt `dist/ZeitPlaner-v1.7.0-release.aab` (Tests, Signaturprüfung mit `jarsigner`/`keytool`, Berechtigungsprüfung ohne `INTERNET`/`CAMERA`). In der Play Console unter **Testen → Interner Test → Neues Release** dieses AAB hochladen und ausrollen. Erst danach funktionieren API-Uploads.
5. **Store-Einträge ausfüllen** (Hilfe in [`store-listing.md`](store-listing.md)):
   - Datenschutzerklärung: `https://github.com/chaotiKKK/ZeitPlaner/blob/main/PRIVACY.md`
   - App-Kategorie: Produktivität; kostenlos; keine Werbung
   - Icon 512×512 PNG, Feature-Grafik 1024×500 PNG, mindestens 2 Telefon-Screenshots (auf Gerät/Emulator aufnehmen; in dieser Build-Umgebung nicht möglich)
   - Kontakt-E-Mail-Adresse und Website/GitHub-Repository
   - Altersfreigabe-Fragebogen, Zielgruppe, App-Inhalte (keine Werbung, keine Nutzerinteraktion, kein Standort-Transfer)
   - **Datensicherheit:** Es werden keine Daten an den Entwickler übertragen. Alle Angaben (inklusive Gesundheitsdaten aus Health Connect) werden nur lokal auf dem Gerät verarbeitet und nicht weitergegeben. Keine Erhebung/Übertragung von Standort, Kontakten, Fotos oder Gesundheitsdaten an Dritte; die App enthält keine Analyse-/Werbe-SDKs.
   - **Health Connect:** Im Play-Console-Bereich „App-Inhalte“ die Health-Connect-Nutzung deklarieren: ausschließlich lesender Zugriff auf `BloodGlucoseRecord`, lokale Speicherung, keine Übertragung, kein Medizinprodukt. Die Pflicht-Rationale-Activity ist im Manifest enthalten.
   - **Sensible Berechtigungen:** `SCHEDULE_EXACT_ALARM`, `USE_FULL_SCREEN_INTENT` (Erinnerungen/Alarme), `FOREGROUND_SERVICE_SPECIAL_USE` (optionale Overlay-Erinnerung), `ACCESS_BACKGROUND_LOCATION` (optionale Geofence-Erinnerungen) und Health-Connect-Berechtigungen in der Play Console erklären. Für Background Location und Full-Screen-Intent kann Google eine gesonderte Prüfung verlangen; die Begründung muss die Kernfunktion „Erinnerungen“ klar beschreiben. `INTERNET` und `CAMERA` sind nicht im Manifest.
   - **Medizinischer Hinweis:** Kein Medizinprodukt, kein zugelassenes CGM-Alarmsystem, keine Diagnose-/Therapieempfehlung; Disclaimer im Store-Text und in der App.

## 2. Service-Account für GitHub Actions

1. In der Play Console unter **Setup → API-Zugriff** ein Google-Cloud-Projekt verknüpfen.
2. In Google Cloud den **Google Play Android Developer API** aktivieren und einen Service-Account mit JSON-Schlüssel anlegen.
3. Die Service-Account-E-Mail in der Play Console unter **Benutzer und Berechtigungen** einladen:
   - Für Uploads in Test-Tracks: „Releases in Test-Tracks verwalten“
   - Für Produktion: „Releases in der Produktion verwalten“ (oder zunächst nur Test-Track und später erweitern)
   - App-Berechtigung für `de.zeitplaner.app` setzen.
4. Im GitHub-Repository unter **Settings → Secrets and variables → Actions → Secrets** anlegen:
   - `ANDROID_KEYSTORE_BASE64`: `base64 -w0 keystore/zeitplaner-release.jks`
   - `ANDROID_KEYSTORE_PASSWORD`: Store-Passwort
   - `ANDROID_KEY_ALIAS`: Key-Alias (Standard `zeitplaner`)
   - `ANDROID_KEY_PASSWORD`: Key-Passwort
   - `PLAY_SERVICE_ACCOUNT_JSON`: kompletter Inhalt der Service-Account-JSON-Datei
5. Die Secrets sind ausschließlich für den Workflow bestimmt. Der Workflow schreibt Keystore und `keystore.properties` nur temporär in den Runner (gitignored) und löscht sie am Ende.

## 3. Automatisch veröffentlichen

GitHub → **Actions → Publish Google Play → Run workflow**:

- `track`: `internal` (empfohlen für den Start), `alpha`, `beta` oder `production`
- `status`: `draft` (sicher, wird in der Console fertiggestellt und geprüft), `inProgress` (stufenweiser Rollout) oder `completed` (Freigabe an alle Nutzer im Track)

Der Workflow `.github/workflows/publish-play.yml` baut mit Tests ein signiertes AAB (`scripts/build-play-bundle.sh`), prüft es und lädt es über die Google-Play-Developer-API hoch (Aktion `r0adkll/upload-google-play`, gepinnt auf Commit `e738b9dd8f2476ea806d921b64aacd24f34515a5` = v1.1.5), inklusive `mapping.txt` für R8-Stacktraces. Ein Upload in `production` wird von Google erst nach Prüfung freigegeben; neue Apps müssen außerdem den geschlossenen/offenen Test bestehen, bevor die Produktion freigeschaltet wird.

## 4. Updates

- **Android:** Nach der Veröffentlichung aktualisiert der Play Store ZeitPlaner automatisch. Die App braucht dafür keine `INTERNET`-Berechtigung und keinen eigenen Updater (die Berechtigung bleibt bewusst entfernt).
- **Neue Version:** `versionName`/`versionCode` in `app/build.gradle.kts`, die Versionskonstante in `desktop/src/main/kotlin/de/zeitplaner/desktop/AppInfo.kt`, Skripte und Store-Texte anheben, Tests bauen, AAB hochladen. Der `versionCode` muss bei jedem Play-Upload steigen (`1.7.0` = 9). `targetSdk` muss die jeweils aktuelle Play-Pflicht erfüllen (seit 31.08.2026: 36).
- **Erster Upload nach Kontoanlage** muss manuell über die Play Console erfolgen (Schritt 1.4). Danach kann der Workflow übernehmen.

## 5. Was ohne Konto nicht geprüft werden konnte

- Die tatsächliche Veröffentlichung, Freigabe und der Rollout in Google Play.
- Der API-Upload mit echten Play-Developer-Zugangsdaten.
- Play-Console-Prüfungen für Health Connect, Full-Screen-Intent, Background Location und Foreground Service.
- Screenshots und visuelle Store-Assets; das AAB selbst wurde lokal gebaut und dessen Signatur/Manifest/targetSdk/16-KB-Alignment geprüft (siehe README).
- Laufzeitverhalten unter Android 15/16 auf Gerät/Emulator (Edge-to-Edge, Alarme, Standort/Geofence, Kamera-Scanner, Health Connect) sowie die Play-Console-Prüfung des Uploads; die Unit-Tests (191) und der Release-Build liefen ohne Gerät.
