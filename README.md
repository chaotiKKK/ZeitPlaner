# ZeitPlaner

**Deutsch** | [English](README.en.md)

**ZeitPlaner** ist eine ganzheitliche Zeit- und Selbstmanagement-App für Android auf Basis von Kalenderwochen (KW 1–53): Tagesübersicht „Heute“, Jahresplaner, Realismus-Check für geplante Zeiträume, Spracheingabe für Aufgaben und Zeiträume, eskalierende Erinnerungen, frei definierbare Aufgabenschritte gegen Prokrastination, frei definierbare Alltagsroutinen mit Rhythmus-Übersicht und optionalen Erinnerungen, ein Post-Scanner mit lokaler OCR-Texterkennung und Dokumentenverwaltung sowie ein lokales Diabetes-Modul mit Glukose-Tagebuch, Health-Connect-Import, Auswertung und Schwellenwert-Alarmen. Zusätzlich gibt es eine portable Windows-Version (Desktop-App auf Kotlin/JVM mit Swing/FlatLaf), die die plattformunabhängige Domain-Schicht und die lokalen Funktionen für Windows 10/11 x64 bereitstellt.

| Feld | Wert |
|---|---|
| App-Name | ZeitPlaner |
| Package | `de.zeitplaner.app` |
| Version | 1.5.0 (versionCode 7) |
| Min SDK | 26 (Android 8.0) |
| Target SDK | 34 (Android 14) |
| UI-Sprachen | Deutsch (Primär), Englisch (Fallback bei englischer Systemsprache) |
| Lizenzen | MIT (Code), CC BY 4.0 (Icons), Apache 2.0 (Material Icons / Bibliotheken), Google APIs Terms (ML Kit) |
| APK | `dist/ZeitPlaner-v1.5.0-release.apk` |
| Windows-App | `dist/ZeitPlaner-v1.5.0-windows-x64.zip` (portabel, Windows 10/11 x64, kein Installer) |
| Repository | [github.com/chaotiKKK/ZeitPlaner](https://github.com/chaotiKKK/ZeitPlaner) |
| Download | [Aktuelles Release (APK & Windows)](https://github.com/chaotiKKK/ZeitPlaner/releases/latest) |

> **Hinweis:** Zum Release `v1.5.0` gehören das Release-APK `dist/ZeitPlaner-v1.5.0-release.apk` (Android 1.5.0, versionCode 7, 191 Android-Tests) und das portable Windows-Paket `dist/ZeitPlaner-v1.5.0-windows-x64.zip` mit Aufgabenschritten, Aufgaben-Abhängigkeiten und Dunkelmodus (209 Tests im Desktop-Modul: 191 geteilte Domain-Tests + 18 Store-Tests).

---

## Funktionen

- **Kategorien** (farbcodiert, erweiterbar): sieben Standardkategorien mit Icon, Farbe, Wochenstunden und Standarddauer sowie eigene Kategorien (Name, Emoji-Icon, Farbe `#RRGGBB`, Wochenstunden 0–168, Standarddauer 5–600 Min).
  - 🏠 Aufräumen `#7FD1C1` · 4 h/Woche · Standard 30 Min
  - 🍽️ Spülen `#A8E6C1` · 3 h/Woche · Standard 20 Min
  - 🧺 Wäsche `#B8E0F2` · 3 h/Woche · Standard 45 Min
  - 📦 Sortieren & Aussortieren `#F2D8A8` · 2 h/Woche · Standard 60 Min
  - 📄 Papierkram `#D9C8F2` · 2 h/Woche · Standard 30 Min
  - 👶 Kind `#F2C8D9` · 20 h/Woche · Standard 120 Min
  - 🎉 Freizeit `#C8F2DC` · 10 h/Woche · Standard 60 Min
  - Summe der Standard-Wochenstunden: 44 h. Standardkategorien sind editierbar, aber nicht löschbar; eigene Kategorien nur löschbar, wenn keine Aufgabe zugeordnet ist.
- **Aufgabenmodell**: Name, Kategorie, Beschreibung, Aufwand 5–600 Min, Wiederholung (einmalig / täglich / wöchentlich / alle N Wochen / monatlich / quartalsweise / jährlich), Priorität (niedrig / mittel / hoch / kritisch), Constraints (nur werktags, nur Wochenende, bestimmte KW-Liste, Tageszeit-Fenster), maximale Eskalationsstufe 0–5 (Default 3), Ruhezeiten (global / eigene / aus), Erinnerungs-Kanäle (Benachrichtigung, TTS, Vibration, Vollbild, Geofence, Overlay), Abhängigkeiten („B erst nach A“, inkl. Kreis-Erkennung), Tags, Startdatum.
- **Schritt für Schritt gegen Prokrastination**: pro Aufgabe bis zu 30 frei definierbare Teilschritte (Titel, Dauer 5–600 Min), sortierbar und löschbar. In der Aufgabenliste erscheinen Fortschritt, der nächste offene Schritt und ein „Fertig“-Button; jeder Klick hakt den nächsten Schritt ab. Der letzte Schritt schließt die Aufgabe automatisch ab. Bei wiederkehrenden Aufgaben werden die Schritte für die nächste Ausführung zurückgesetzt, beim Wiederöffnen einer einmaligen Aufgabe ebenfalls. Die normale Erledigt-Checkbox bleibt erhalten.
- **Alltag & Rhythmus** (Tab „Alltag“): frei definierbare Routinen mit Name, Wochentagen (Mo–So), Startzeit, Dauer (5–600 Min), optionaler Kategorie und Notiz. Tagesansicht mit Wochenleiste (7 Tage, Vor-/Zurück-Woche, Sprung zu heute), Abhaken für heute und vergangene Tage (Zukunft gesperrt), Tagesfortschritt, Serie (aufeinanderfolgende geplante Tage) und Wochenstatistik.
  - **Optionale Routinerinnerungen** (Standard: aus; bestehende Routinen bleiben unverändert): pro Routine ein-/ausschaltbar mit Vorlauf 0/5/10/15/30/60/120/240 Min, Kanälen Benachrichtigung (immer Basis) plus optional Sprachansage, Vibration, Vollbild und Overlay (Geofence ist für Routinen ausgeschlossen) sowie maximaler Eskalationsstufe 0–5 (Standard 3, Vorbelegung aus den Einstellungen). Der Erinnerungszeitpunkt ist die Startzeit am geplanten Tag minus Vorlauf und darf über Mitternacht in den Vortag reichen. Globale Ruhezeiten gelten auch für Routinen (Verschiebung bis zum Ende der Ruhezeit ohne Stufenerhöhung), es gibt keine rutinenspezifische Ruhezeit. Benachrichtigungen, Vollbild und Overlay teilen sich die bestehenden Erinnerungskanäle; „Erledigt“ setzt ein Check-in für den Routinentag und plant die nächste Erinnerung, „Später“ eskaliert mit derselben Aufschubtabelle wie Aufgaben. Ein Tipp auf die Benachrichtigung öffnet den Tab „Alltag“. Routinen ohne aktivierte Erinnerung bleiben rein check-in-basiert.
- **Post & Dokumente** (Button „Post“ oben im Aufgaben-Bildschirm): Kamera-Scan mit ML Kit Document Scanner auf dem Gerät (automatische Kantenerkennung, Perspektivkorrektur, Drehung, Filter; bis 20 Seiten, Galerie-Import erlaubt) und Systemkamera-Rückfall für Einzelfotos, falls Google Play-Dienste oder das Scanner-Modul fehlen. Seiten werden als hochauflösende JPEGs in den privaten App-Speicher kopiert; die lokale OCR (ML Kit Text Recognition, gebündeltes Latein-Modell) schlägt einen Titel vor und liefert bearbeitbaren, durchsuchbaren Text. Verwaltung mit Titel, Typ (Brief/Rechnung/Behörde/Vertrag/Mitteilung/Sonstiges), Status (Neu/Zu erledigen/Wartet/Erledigt/Archiviert), Absender, Empfänger, Dokumentdatum, Fälligkeitsdatum, Aktenzeichen, Tags und Notizen; Suche über Metadaten und OCR-Text, Statusfilter, Fälligkeitsfilter (Alle / Fällig / Überfällig mit Zählern; erledigte und archivierte Dokumente zählen nie als fällig), Seiten hinzufügen/entfernen/umsortieren, Vollbild-Viewer mit Pinch-Zoom sowie Löschen inklusive Bilddateien.
- **Diabetes & Glukose** (Karte „Glukose & Alarme“ im Tab „Alltag“, eigener Diabetes-Bildschirm mit Zurück-Pfeil): lokales Glukose-Tagebuch mit manueller Eingabe (mg/dL oder mmol/L, Notiz optional), Health-Connect-Import (nur lesend; Android 9+, auf Android 14+ Teil des Systems, auf älteren Geräten mit Health-Connect-App), CSV-Import/-Export über die System-Dateiauswahl und Löschen einzeln oder gesamt. Der Bildschirm zeigt den letzten Wert mit Status und Quellangabe, Trend (↑↑/↗/→/↘/↓↓), 24-Stunden-Kurve mit Zielband und kritischen Linien, Auswertung für 7/14/30 Tage (Zeit im Zielbereich, unter/über Ziel, Durchschnitt, Min–Max, GMI-Schätzwert ab 12 Messwerten) sowie die Liste der letzten Werte (30er-Schritte nachladbar, einzeln löschbar).
  - **Health Connect**: liest ausschließlich `BloodGlucoseRecord` (Blutzucker), schreibt nie in Health Connect und greift nicht per Bluetooth auf Sensoren zu. Voraussetzung ist, dass die Sensor-/Glukose-App Werte in Health Connect ablegt. Erster Abgleich: letzte 29 Tage (Sicherheitsabstand zur 30-Tage-Grenze); danach inkrementell mit 6 h Überlappung und Dedupe über die Health-Connect-Record-ID. Optional Hintergrund-Lesezugriff für automatische Abgleiche (WorkManager, frühestens ca. alle 15 Minuten; System kann verzögern). Solange ZeitPlaner geöffnet ist, gleicht die App automatisch ab: beim App-Start bzw. bei Rückkehr in den Vordergrund, beim Öffnen oder Zurückkehren zum Diabetes-Bildschirm und dort alle 60 Sekunden, solange er sichtbar ist (höchstens einmal pro 30 Sekunden); manuelles „Jetzt synchronisieren“ geht jederzeit.
  - **Alarme**: konfigurierbare Grenzen (Standard: kritisch niedrig < 54, niedrig < 70, Ziel 70–180, hoch > 180, kritisch hoch > 250 mg/dL), Einheit mg/dL oder mmol/L, Alarm ein/aus (Standard: aus), Wiederholung 5–240 Min (Standard 15). Hochpriorisierte Benachrichtigung mit Alarmton/Vibration und Aktion „Bestätigen“; nur frische Werte (≤ 30 Min) lösen aus, 5 mg/dL Hysterese verhindert Flattern, Verschärfung (niedrig → kritisch niedrig bzw. hoch → kritisch hoch) alarmiert sofort.
  - **Sicherheit**: kein Medizinprodukt, kein zugelassenes CGM-Alarmsystem, keine Dosierungsempfehlung. Alarme hängen von verfügbaren, synchronisierten Daten ab und können verspätet oder gar nicht ausgelöst werden. Ein Disclaimer wird im Diabetes-Bildschirm, in der Health-Connect-Datenschutzerklärung und in Alarmtexten angezeigt.
- **Heute-Übersicht** (Planer-Tab, oberste Karte): Tages-Dashboard über alle Module mit drei antippbaren Kacheln – fällige/überfällige Aufgaben, erledigte/offene Alltagsroutinen und fällige/überfällige Post. Darunter bis zu drei Aufgaben im Blick mit direktem Abhaken (einmalige Aufgabe wird geschlossen, wiederkehrende plant den nächsten Termin) oder Tipp auf den Text für den Aufgaben-Editor, bis zu drei offene Routinen mit direktem Abhaken für heute sowie ein Hinweis auf weitere Einträge. Überfällige Post und Aufgaben werden rot hervorgehoben; alle Aktionen nutzen die bestehenden lokalen Repositories. Die Karte hat einen eigenen ViewModel-Zustand mit Minuten-Ticker: Routine-Check-ins und Dokumentänderungen lösen keine Neuberechnung des Jahresplaners mehr aus, und der Tageswechsel wird spätestens nach einer Minute sichtbar.
- **Aufgabenliste**: Filter „Alle / Offen / Heute / Überfällig / Erledigt“ mit Zählern; überfällige offene Aufgaben (Erinnerungszeitpunkt vor dem heutigen Tagesbeginn) tragen einen roten „Überfällig“-Chip. Im Aufgaben-Editor lässt sich eine bestehende Aufgabe über das Kopier-Symbol duplizieren: Die Kopie übernimmt die Felder der Aufgabe als neue, noch ungespeicherte Aufgabe mit dem Namen „… (Kopie)“, setzt Mikroschritte zurück, legt ein vergangenes Erinnerungsdatum nicht in die Vergangenheit und aktiviert bei einer erledigten Aufgabe die Erinnerung wieder. Die Kopie wird erst mit „Speichern“ angelegt.
- **Jahresplaner**: KW 1–53 in vier Quartalskarten, gespeicherte Pläne farbig in den KW-Zellen (Ampelfarbe), Planauswahl mit Details und Löschen, Hervorhebung des zuletzt gespeicherten Plans.
- **Planen – Modus A „Zeitraum vorgeben → Realismus-Check“**: Zeitraum als Quartal, Monat oder beliebige KW-Spanne (auch per Sprache); Aufgaben einzeln, mehrere oder alle; Auslastung gesamt und je Kategorie mit Fortschrittsbalken; Ampel-Bewertung; bei Rot konkreter Vorschlag mit Zusatzzeit, Aufgaben zum Verschieben, Verlängerung und Zerlegen.
- **Planen – Modus B „Aufgaben vorgeben → Zeitraum berechnen“**: Startjahr und Start-KW (auch per Sprache); Berechnung des frühesten realistischen Zeitraums inkl. Wiederholungen und Constraints; grafische Hervorhebung im Jahresplaner nach dem Speichern.
- **Spracheingabe**: systemeigene Erkennung (`RecognizerIntent`, `de-DE`) mit deterministischem deutschen Text-Parser als Auswertung und als Fallback-Dialog, wenn keine Spracherkennung verfügbar ist. Funktioniert offline für Aufgaben, Zeiträume, Start-KW und Alltagsroutinen. Für Routinen parst der Parser Name, Tage (täglich, werktags, Wochenende oder einzelne Wochentage), Startzeit („um 7“, „7 Uhr“, „7:30“), Dauer, Kategorie, Erinnerung an/aus, Vorlauf (Minuten, „halbe/viertel Stunde“, Stunden bis max. 240 Min), Kanäle (Vibration, Sprachansage, Vollbild, Overlay; „ohne Vibration“) und maximale Eskalationsstufe 0–5. Das Mikrofon im Alltag-Header öffnet den vorbefüllten Routine-Editor.
- **Eskalierende Erinnerungen**: Erinnerungszeitpunkt pro Aufgabe und optional pro Alltagsroutine, Kanäle opt-in, Stufen 0–5, „Später“ verkürzt den Abstand und erhöht die Stufe bis zur eingestellten Maximalstufe; Notification-Aktionen „Erledigt“/„Später“; Vollbild-Activity ab Stufe 3; Overlay-Karte ab Stufe 4 – jeweils für Aufgaben und Routinen.
- **Zuverlässigkeit**: AlarmManager (exakte Alarme, ungenaue als Fallback), WorkManager-Watchdog alle 15 Min für fällige Aufgaben- und Routinerinnerungen (setzt auch zukünftige wartende Aufgaben-Alarme erneut), Wiederherstellung nach Neustart/Update/Zeitänderung sowie beim App-Start für beide Erinnerungsarten (`RescheduleWorker`; bereits sichtbare Benachrichtigungen werden nicht wiederholt), Geofence-Neu-Registrierung, Wiederholungslogik für verpasste Erinnerungen.
- **Einstellungen**: globale Ruhezeiten, TTS-Master-Schalter, Standard-Eskalationsstufe, Kategorienverwaltung, Berechtigungsstatus mit direkten Aktionen, Formel-Dialog, Über-Bereich.
- **Design**: Türkis (`#00695C` / Pastell `#B9F3EA`) + Pastellgrün (`#C8F2DC`), hoher Kontrast, große lesbare Typografie, Hell- und Dunkelmodus, Material 3.
- **Datenschutz**: alle Daten bleiben lokal (Room + DataStore, Scan-Bilder unter `filesDir/scans/`); **keine `INTERNET`-Berechtigung** (per Manifest-Merger entfernt), kein Konto, keine Cloud, keine Analytics. Health-Connect-Werte werden nur gelesen und lokal in der Datenbank gespeichert; Health Connect wird nie beschrieben. Die Scan-Bilder sind nicht in den Android-Backup-Regeln enthalten; die Datenbank mit Metadaten/OCR-Text/Glukosewerten, Routinen, Check-ins und Erinnerungsfeldern sowie die DataStore-Einstellungen (inklusive `zeitplaner_diabetes`) können über Android Auto-Backup bzw. Geräteübertragung gesichert werden, wenn der Nutzer dies systemweit aktiviert hat. Es gibt keine eigene Cloud und keine App-eigene Upload-Funktion.

---

## Projektstruktur

```
app/src/main/java/de/zeitplaner/app/
  core/AppCoordinator.kt          In-Process-Navigation/Highlight/Voice-Draft
  data/local/                     Room: Entities, DAOs, Converters, Mappers, Seed-Callback
  data/repository/                SettingsRepository, TaskRepository, PlanRepository, RoutineRepository, DocumentRepository,
                                  DiabetesRepository, DiabetesSettingsRepository
  data/healthconnect/             HealthConnectDataSource (Status, Berechtigungen, paginiertes Lesen von BloodGlucoseRecord)
  di/AppModule.kt                 Hilt-Provider (Room inkl. MIGRATION_1_2 + MIGRATION_2_3 + MIGRATION_3_4, DAOs)
  domain/model/Models.kt          RecurrenceType, Priority, QuietHoursMode, PlanMode, ReminderChannels, DocumentType, DocumentStatus, CategorySpec, TaskSpec, DefaultCategories
  domain/diabetes/                GlucoseModels, GlucoseCalculator (Umrechnung, Statistik, Trend), GlucoseAlarmEvaluator, GlucoseCsv, HealthConnectSyncPolicy
  domain/documents/               DocumentUtils (Titelvorschlag, Tags, OCR-Text zusammenführen), DocumentDueRules (offen/fällig/überfällig)
  domain/rhythm/RhythmCalculator.kt  Tage-Maske, Serie, Wochenstatistik
  domain/rhythm/RoutineReminderCalculator.kt  Vorlauf, Erinnerungszeitpunkt, nächste Erinnerung, Kulanz
  domain/tasks/TaskRules.kt       Einmalig-erledigt, Heute fällig, Überfällig, Kopiername
  domain/today/TodayOverviewCalculator.kt  Tagesübersicht für Aufgaben, Routinen und Post
  domain/planner/                 Period.kt (ISO-KW, Monate, Quartale, WeekListParser), RecurrenceCalculator, PlanningEngine
  domain/reminder/                QuietHours, EscalationPolicy, DependencyRules
  domain/voice/VoiceParser.kt     deutscher Aufgaben-/Zeitraum-/Routine-Parser
  reminders/                      ReminderScheduler, ReminderDelivery, ReminderReceiver, GeofenceManager/Receiver,
                                  RoutineReminderScheduler, RoutineReminderReceiver, RoutineReminderDelivery,
                                  ReminderOverlayService, ReminderFullScreenActivity, Workers (inkl. DiabetesSyncWorker), ReminderTts,
                                  DiabetesAlarmNotifier, DiabetesAlarmReceiver
  ui/                             MainActivity, App (Navigation + 5 Bottom-Tabs), AppViewModel, Theme, Komponenten
  ui/planner|tasks|plan|settings|rhythm  Screens + ViewModels (inkl. TodayCard mit eigenem TodayViewModel im Planer, Überfällig-Filter und Duplizieren im Aufgabenbereich)
  ui/documents/                   DocumentScanner.kt (ML Kit + Systemkamera-Rückfall), DocumentImages.kt, Screens + ViewModels
  ui/diabetes/                    DiabetesScreen, DiabetesViewModel, DiabetesDialogs, GlucoseChart, DiabetesUiHelpers,
                                  HealthConnectRationaleActivity (Datenschutz-/Zweckseite für Health Connect)
  ui/voice/VoiceInputButton.kt    Spracherkennung + Fallback-Dialog
app/src/test/java/...             191 JUnit-4-Unit-Tests
scripts/build-release-apk.sh      Keystore-Erzeugung, Tests, Release-Build, apksigner-Prüfung inkl. Signaturregel-Prüfung
desktop/src/main/kotlin/de/zeitplaner/desktop/
  Main.kt, ui/MainFrame.kt        Einstieg (--version, --selfcheck, --data-dir), Fenster mit 7 Tabs, Infobereich, Erinnerungs-/Alarmdialoge
  model/DesktopModels.kt          @Serializable-Modelle + Mapper auf die geteilte Domain-Schicht
  data/DesktopStore.kt            Lokaler JSON-Speicher, Backup, CSV, Aufgaben-/Routine-/Post-/Glukose-/Planlogik
  ui/                             Ui.kt, AppIcon.kt, TodayPanel, TasksPanel, PlannerPanel, RoutinesPanel, DiabetesPanel, DocumentsPanel, SettingsPanel
desktop/src/test/kotlin/de/zeitplaner/desktop/data/DesktopStoreTest.kt  18 Store-Tests (Desktop-Modul)
desktop/build.gradle.kts          Kotlin/JVM-Modul; bindet app/.../domain und die zugehörigen Tests ein
scripts/build-windows.sh          Tests, Fat-JAR, Temurin-17-JRE, Launch4j-EXE, Icon und ZIP nach dist/
```

Stack: Kotlin 2.0.20, Jetpack Compose (BOM 2024.09.03), Material 3, Navigation Compose 2.8.0, Room 2.6.1 (KSP), DataStore Preferences 1.1.1, WorkManager 2.9.1, Hilt 2.52, Play Services Location 21.3.0, ML Kit Document Scanner 16.0.0 (Google Play-Dienste), ML Kit Text Recognition 16.0.1 (gebündeltes Latein-Modell), kotlinx-coroutines-play-services 1.9.0, AndroidX Health Connect `connect-client` 1.1.0-alpha08, AGP 8.5.2, Gradle 8.7, JDK 17. Hinweis zur Health-Connect-Version: `1.1.0-alpha08` ist bewusst gepinnt, weil sie `BloodGlucoseRecord` samt `BloodGlucose`-Einheit enthält und mit `compileSdk 34` / AGP 8.5.2 kompiliert; `1.1.0` stabil verlangt `compileSdk 36` und AGP ≥ 8.9.1.

Desktop-Modul (`:desktop`): Kotlin/JVM 17, Swing + FlatLaf 3.5.4, kotlinx.serialization-json 1.7.3, JUnit 4.13.2; es bindet die reine Kotlin-Domain-Schicht aus `app/src/main/java/de/zeitplaner/app/domain` samt Tests unverändert ein.

---

## Bauen & Signieren

Voraussetzungen: JDK 17, Android SDK mit Plattform 34 und Build-Tools 34.0.0. `ANDROID_HOME` setzen oder `local.properties` mit `sdk.dir=...` anlegen.

```bash
export JAVA_HOME=/pfad/zu/jdk-17
export ANDROID_HOME=/pfad/zu/android-sdk

# Unit-Tests
./gradlew testDebugUnitTest

# Debug-APK
./gradlew assembleDebug

# Signierte Release-APK inkl. Tests, Keystore-Erzeugung und Signaturprüfung
./scripts/build-release-apk.sh
# optional z. B. --no-daemon bei wenig RAM
```

Ergebnis: `dist/ZeitPlaner-v1.5.0-release.apk` (Kopie aus `app/build/outputs/apk/release/`).

**Signierung:** Beim ersten Lauf erzeugt das Skript einen lokalen 4096-Bit-RSA-Keystore unter `keystore/zeitplaner-release.jks` und schreibt die Zugangsdaten in die gitignorierte Datei `keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`). Beide Dateien sind für zukünftige Updates derselben App nötig und dürfen nicht verloren gehen oder veröffentlicht werden. Alternativ kann `keystore.properties` vorab selbst angelegt werden; `app/build.gradle.kts` liest sie. Ohne `keystore.properties` fällt Gradle für lokale Builds auf Debug-Signierung zurück; das Release-Skript akzeptiert eine solche Debug-Signatur nicht (siehe unten). R8 (Minify + Resource-Shrinking) ist für Release aktiv.

---

## Windows-Version (Desktop)

Zusätzlich zur Android-App gibt es ein portables Windows-Paket für Windows 10/11 (x64). Es ist kein Installer und kein Java auf dem PC nötig: Im ZIP liegen `ZeitPlaner.exe`, das Fat-JAR (`app/ZeitPlaner.jar`), eine gebündelte Eclipse-Temurin-17-JRE (`runtime/`) sowie `ZeitPlaner.bat` als Start-Fallback. Die EXE ist nicht signiert (SmartScreen-Hinweis möglich); das Paket braucht keine Admin-Rechte.

**Bauen:**

```bash
export JAVA_HOME=/pfad/zu/jdk-17
./scripts/build-windows.sh
```

Voraussetzungen: bash, JDK 17, `curl`, `unzip`, `zip`, `tar`, `python3`. Das Skript lädt einmalig Launch4j 3.50 und die Temurin-17-JRE nach `desktop/build/windows-cache/` (danach offline nutzbar), führt `:desktop:test` und `:desktop:fatJar` aus, erzeugt das Icon, baut `ZeitPlaner.exe`, prüft PE-Header und eingebettetes JAR, schreibt `LIESMICH.txt` und `THIRD-PARTY-NOTICES.txt` und erstellt `dist/ZeitPlaner-v1.5.0-windows-x64.zip` (ca. 49 MB, 387 Dateien). Vorhandene Android-APKs in `dist/` werden nicht angefasst.

**Starten und Daten:**

- `ZeitPlaner.exe` starten (oder `ZeitPlaner.bat`, falls SmartScreen/Virenscanner die EXE blockieren).
- Alle Daten liegen lokal in `%APPDATA%\ZeitPlaner\zeitplaner.json` (kein Internet, kein Konto, keine Cloud). Anderer Ordner: `ZeitPlaner.exe --data-dir=Pfad`.
- Die Windows-App nutzt einen eigenen Datenbestand; die Android-Datenbank wird nicht übernommen. Glukosewerte lassen sich per CSV austauschen.
- Schließen des Fensters blendet die App in den Infobereich (Systemtray) aus; beendet wird sie über das Tray-Symbol oder `Datei → Beenden`.
- Startoptionen: `--data-dir=Pfad` sowie `--english` / `--german` funktionieren auch mit `ZeitPlaner.exe`. `--version` und `--selfcheck` (Headless-Selbsttest von Store und Domain-Logik) über die Konsole aufrufen: `runtime\bin\java.exe -jar app\ZeitPlaner.jar --selfcheck` (die GUI-EXE gibt keine Konsolenausgabe aus).

**Enthaltene Funktionen:** Heute-Übersicht; Aufgaben (einmalig/wiederkehrend, Filter, Suche, Duplizieren, Erledigen, Erinnerungen, Aufgabenschritte mit Fortschritt und „Schritt fertig“, Aufgaben-Abhängigkeiten mit Zyklusprüfung und Erinnerungs-Sperre); Planer (Jahresplaner mit gespeicherten Plänen, Modus A und Modus B); Alltag/Routinen (Wochenleiste, Abhaken für heute/vergangene Tage, Serie, Wochenbilanz); Diabetes (Handeingabe, CSV-Import/-Export mit Dedupe, 24-h-Kurve, Auswertung 7/14/30 Tage, Schwellenwert-Alarme); Post/Dokumente (Suche, Status-/Fälligkeitsfilter, Notizen, Tags, optionale lokale Dateiverknüpfung); Einstellungen (Kategorien, Darstellung mit Hell-/Dunkelmodus, globale Ruhezeiten, Datenordner, JSON-Sicherung Import/Export).

**Bewusste Grenzen der Windows-Version:**

- Erinnerungen und Glukose-Alarme werden nur angezeigt, solange die App läuft oder im Infobereich bleibt; es gibt keinen Windows-Autostart-Dienst und keine geplanten Aufgaben außerhalb der laufenden App.
- Health Connect, Kamera-Scan/OCR, Standort-Geofence, Sprachsteuerung, Vollbild-/Overlay-Erinnerungen und Sprachansage (TTS) sind nicht portiert; Routinen haben keine Erinnerungen, nur Check-ins.
- Kein Medizinprodukt und kein zugelassenes CGM-Alarmsystem; keine Dosierungsempfehlung. Alarme können verspätet oder gar nicht auslösen.

**Geprüft:** `./gradlew :desktop:test` (209 Tests grün: 191 geteilte Domain-Tests + 18 Store-Tests), `./gradlew :desktop:fatJar`, Headless-Selbsttest `java -jar ... --selfcheck` (alle Punkte ok), PE-Header von `ZeitPlaner.exe`, eingebettetes JAR (MainKt, FlatLaf, kotlinx.serialization), ZIP-Integrität (`unzip -t`). **Nicht geprüft:** Die Swing-Oberfläche wurde in dieser Umgebung nicht gestartet (kein Display), und `ZeitPlaner.exe` wurde nicht unter Windows ausgeführt (kein Windows/Wine). Der erste echte Start, Layout, Dunkelmodus-Umschaltung, Aufgabenschritte/-Abhängigkeiten, Tray-Verhalten, Erinnerungs-/Alarmdialoge, CSV-Dateidialoge und die EXE unter Windows (inklusive SmartScreen-Warnung) müssen auf einem Windows-Rechner geprüft werden.

## Backup- & Signierregeln

- **Backup-Regeln:** `backup_rules.xml` (Android 8–11) und `data_extraction_rules.xml` (Android 12+) schließen ausschließlich ein: die Room-Datenbank `database/` (alle Tabellen inklusive `routines` mit den neuen Erinnerungsfeldern, `routine_checkins`, Aufgaben, Schritte, Dokumente, Glukose), den DataStore-Ordner `file/datastore/` (Einstellungen inklusive `zeitplaner_settings` und `zeitplaner_diabetes`) sowie `sharedpref/`. Nicht enthalten sind die Post-Scan-Bilder unter `filesDir/scans/`, Cache- und temporäre Dateien. Die Regeln gelten für Cloud-Backup und Geräteübertragung, aber nur wenn der Nutzer das Android-Backup systemweit aktiviert; die App bietet keine eigene Cloud und keine Upload-Funktion. Android-Alarme und WorkManager-Zustände werden nicht gesichert, sondern beim App-Start (`RescheduleWorker` nach Backup-Wiederherstellung oder Force-Stop), nach Neustart/Update/Zeitänderung (`RescheduleWorker`) bzw. durch den Watchdog aus der Datenbank neu aufgebaut.
- **Signierregeln:** Release-Builds werden mit dem Release-Keystore signiert (Zertifikats-DN `CN=ZeitPlaner, OU=Mobile, O=ZeitPlaner, C=DE`, RSA 4096). `scripts/build-release-apk.sh` führt Tests und Release-Build aus, prüft die APK mit `apksigner verify --print-certs` und **bricht ab**, wenn `apksigner` fehlt, der Debug-Schlüssel (`CN=Android Debug`) verwendet wurde oder der Signer-DN nicht dem erwarteten Release-DN entspricht; die fehlerhafte APK wird dabei nicht nach `dist/` übernommen. Keystore (`keystore/`) und `keystore.properties` sind in `.gitignore` ausgeschlossen und dürfen nicht eingecheckt oder geteilt werden. Release-Builds enthalten keine `INTERNET`- und keine `CAMERA`-Berechtigung (wird bei der APK-Prüfung verifiziert).

---

## Datenbank & Migration

Room-Datenbank `zeitplaner.db`, **Version 4** (Schema exportiert unter `app/schemas/de.zeitplaner.app.data.local.AppDatabase/4.json`). `MIGRATION_1_2`, `MIGRATION_2_3` und `MIGRATION_3_4` erweitern bestehende Datenbanken ohne Datenverlust:

| Tabelle | Zweck | Schlüssel / Beziehungen |
|---|---|---|
| `task_steps` | frei definierbare Aufgabenschritte | `taskId` → `tasks.id` (CASCADE), Index `taskId` |
| `routines` | frei definierbare Alltagsroutinen inkl. optionaler Erinnerungsfelder (`reminderEnabled`, `reminderLeadMinutes`, `channels`, `maxEscalation`, `reminderAt`, `reminderDay`, `isReminderActive`, `escalationLevel`) | `categoryId` → `categories.id` (SET NULL), Index `categoryId` |
| `routine_checkins` | Abhakungen pro Routine und Tag | PK `(routineId, epochDay)`, `routineId` → `routines.id` (CASCADE), Index `epochDay` |
| `documents` | Dokument-Metadaten, Status, Tags, OCR-Text | – |
| `document_pages` | Seitenreihenfolge und Bilddateinamen | `documentId` → `documents.id` (CASCADE), Index `documentId` |
| `glucose_readings` | lokales Glukose-Tagebuch (Wert, Zeitpunkt, Quelle, externe ID, Notiz) – neu in Version 3 | Index `timestamp`, eindeutiger Index `externalId` (NULL erlaubt für manuelle Einträge) |

`MIGRATION_3_4` ergänzt `routines` per `ALTER TABLE` um acht Spalten mit den Defaults `reminderEnabled=0`, `reminderLeadMinutes=0`, `channels=1` (Benachrichtigung), `maxEscalation=3`, `isReminderActive=0`, `escalationLevel=0` sowie die nullable Spalten `reminderAt` und `reminderDay`. Bestehende Routinen bleiben dadurch ohne Erinnerung und mit erhaltenen Check-ins; die SQL-Statements wurden gegen die exportierten Schemas 3 und 4 abgeglichen (Spalten, Affinitäten, `NOT NULL`, Defaults, Indizes, Fremdschlüssel inkl. `ON DELETE`).

Die Scan-Bilder liegen als JPEG unter `filesDir/scans/` (nicht in der Datenbank). Die SQL-Statements aller drei Migrationen wurden gegen die exportierten Schemas 2, 3 und 4 abgeglichen; ein instrumenteller Migrationstest auf Gerät/Emulator war in dieser Umgebung nicht möglich. Diabetes-Einstellungen, letzter Sync-Zeitpunkt und Alarm-Hysteresezustand liegen in einem separaten DataStore (`zeitplaner_diabetes`).

---

## Berechnungsformel (dokumentiert & getestet)

Die gesamte Rechenlogik liegt als reines Kotlin ohne Android-Abhängigkeiten in `domain/planner` und `domain/reminder` und wird von Unit-Tests abgedeckt. Derselbe Text ist in der App unter **Einstellungen → Berechnung → Berechnungsformel anzeigen** abrufbar.

### Kalender (ISO 8601)

- KW 1 ist die Woche, die den 4. Januar enthält; Wochen beginnen am Montag. Ein Jahr hat 53 Wochen, wenn der 1. Januar ein Donnerstag ist oder ein Schaltjahr an einem Mittwoch beginnt (2026: 53 Wochen).
- Jahr = KW 1–52/53. Quartal: Q1 = KW 1–13, Q2 = 14–26, Q3 = 27–39, Q4 = 40–Jahresende (52 oder 53).
- Monat = alle Wochen, deren Donnerstag in den Monat fällt (4 oder 5 Wochen; z. B. März 2026 = KW 10–13, Dezember 2026 = KW 49–53).
- KW-Constraints sind Listen von KW-Nummern 1–53 (`10, 12–14`, `kw 5 bis 7`). Bei Wiederholungen wird die KW-Nummer jahresübergreifend verglichen (KW 1 in 2026 und 2027 ist „KW 1“).

### Ausführungen im Zeitraum (Wiederholungen)

- **Einmalig (ONCE)**: zählt im Zeitraum immer als **1** Ausführung; liegt die optional erlaubte KW außerhalb, wird der Aufwand trotzdem eingeplant und der Hinweis `AllowedWeeksOutside` gezeigt. Abgeschlossene einmalige Aufgaben werden ignoriert (nicht geplant, nicht auswählbar).
- **Täglich (DAILY)**: jeder Tag ab Startdatum (Anker), gefiltert nach „nur werktags“ / „nur Wochenende“ und erlaubten KW.
- **Wöchentlich / alle N Wochen**: Anker + 7 Tage / + 7·N Tage, danach Verschiebung auf den nächsten erlaubten Tag (Mo–Fr bzw. Sa/So, maximal 6 Tage nach vorn). KW-Filter und Zeitraumgrenzen gelten für das verschobene Datum.
- **Monatlich / quartalsweise / jährlich**: gleicher Tag-im-Monat wie der Anker, begrenzt auf das Monatsende (z. B. 31.01. → 28.02.), alle 1 / 3 / 12 Monate, danach Verschiebung auf den nächsten erlaubten Tag. Bei jährlich am 29.02. wird in Nicht-Schaltjahren der 28.02. verwendet.
- **Nächster Termin** (`nextOccurrenceAfter`) ist die erste Ausführung strikt nach dem heutigen Datum; „Erledigt“ bei Wiederholungen plant die Erinnerung auf diesen Termin mit derselben Uhrzeit.

### Modus A – Zeitraum vorgeben → Realismus-Check

Für jede genutzte Kategorie *k* und den Zeitraum mit *W* Wochen:

```
Bedarf(k)      = Σ über Aufgaben a in k:  geschätzte Minuten(a) × Ausführungen(a, Zeitraum)
Kapazität(k)   = Wochenstunden(k) × 60 × W
Auslastung(k)  = Bedarf(k) ÷ Kapazität(k)              (Kapazität 0 und Bedarf > 0  →  unendlich / rot)
```

- **Gesamtauslastung** = Σ Bedarf aller gewählten Aufgaben ÷ Σ Kapazität aller Kategorien, die gewählte Aufgaben enthalten. (Es werden nur genutzte Kategorien berücksichtigt; nicht genutzte Kategorien verdünnen die Auslastung nicht.)
- **Ampel** (ganzzahlig exakt, ohne Rundungsfehler):
  - 🟢 **Realistisch**: Auslastung < 80 % (Bedarf·5 < Kapazität·4)
  - 🟡 **Machbar, aber knapp**: 80 % ≤ Auslastung ≤ 100 %
  - 🔴 **Unrealistisch**: Auslastung > 100 % (Bedarf > Kapazität)
  - Bedarf 0 → grün; Kapazität 0 mit Bedarf > 0 → rot.
- **Gesamtampel** = schlechteste Ampel aus Gesamtauslastung und allen Kategorie-Ampeln (Reihenfolge grün < gelb < rot). So wird eine überlastete Kategorie auch dann rot, wenn andere Kategorien viel Luft haben.
- **Hinweise** (gelbe Box): keine Ausführung im Zeitraum (`NoOccurrence`), erlaubte KW einer einmaligen Aufgabe außerhalb (`AllowedWeeksOutside`), Tageszeit-Fenster kürzer als der geschätzte Aufwand (`TimeWindowShorterThanTask`), Kategorie mit 0 Wochenstunden (`ZeroCategoryCapacity`).

**Rot-Vorschlag** (nur bei Gesamtampel rot):

- **Zusatzbedarf** = Σ Fehlbeträge `max(0, Bedarf(k) − Kapazität(k))` aller überlasteten Kategorien, ausgegeben als „Du brauchst … mehr Zeit“.
- **Aufgaben verschieben**: je überlasteter Kategorie werden die Aufgaben mit dem größten Bedarf (Minuten im Zeitraum) absteigend ausgewählt, bis die Summe ihres Bedarfs den Fehlbetrag deckt.
- **Verlängern**: Test der Zeitraumlänge +1 bis +52 Wochen durch vollständige Neuberechnung (inkl. zusätzlicher Wiederholungen); vorgeschlagen wird die kleinste Zahl zusätzlicher Wochen, bei der keine Kategorie mehr über 100 % liegt. Hat eine überlastete Kategorie 0 Wochenstunden oder bleibt eine Kategorie durch wiederkehrende Aufgaben dauerhaft überlastet, ist `extensionWeeks = null`; der Text nennt dann „Wochenstunden erhöhen bzw. Wiederholung reduzieren“.
- **Zerlegen**: Aufgaben ab 120 Minuten geschätztem Aufwand, absteigend nach Dauer, maximal drei Kandidaten.

### Modus B – Aufgaben vorgeben → Zeitraum berechnen

- Eingabe: gewählte offene Aufgaben, Start-KW (Jahr + KW 1–52/53) und Horizont (Standard 53 Wochen).
- Für Länge *L* = 1, 2, 3, … bis 53 wird der Zeitraum `[Start, Start + (L−1) Wochen]` (jahresübergreifend) vollständig wie in Modus A analysiert.
- Ein Zeitraum ist **realistisch machbar**, wenn:
  1. jede genutzte Kategorie `Bedarf(k) ≤ Kapazität(k)` erfüllt (Auslastung ≤ 100 %, also grün oder gelb), **und**
  2. jede einmalige Aufgabe mit KW-Constraint mindestens eine ihrer erlaubten KW-Nummern im Zeitraum hat.
- Ausgegeben wird der **erste** (kürzeste) Zeitraum, der beide Bedingungen erfüllt; seine Auslastung kann gelb (bis 100 %) oder grün sein. Die Analyse wird im Ergebnis und im Jahresplaner farbig dargestellt.
- Kein Treffer: Grund wird unterschieden in `ZERO_CAPACITY` (mindestens eine Kategorie mit 0 Wochenstunden), `WEEK_CONSTRAINTS` (KW-Constraints im letzten geprüften Zeitraum nicht erfüllt) und `NOT_ENOUGH_CAPACITY` (dauerhafte Überlast, typischerweise durch wiederkehrende Aufgaben, deren Wochenbedarf die Wochenstunden übersteigt); zusätzlich wird die Auslastung nach dem vollen Horizont angezeigt.

### Erinnerungen, Eskalation, Ruhezeiten, Abhängigkeiten

- **Kanäle** (Bitmaske): Benachrichtigung (Basis), TTS, Vibration, Vollbild, Geofence, Overlay. Ist mindestens ein Kanal gewählt, wird die Benachrichtigung immer mitgeführt (sie trägt die Aktionen „Erledigt“ und „Später“); Maske 0 = keine Erinnerung.
- **Eskalationsstufen 0–5**, effektive Stufe = `min(Stufe, maxEskalationsstufe)`:
  - „Später“-Abstand (Minuten) nach aktueller Stufe: `0→10, 1→5, 2→3, 3→2, 4→1, 5→1`.
  - Jedes „Später“ erhöht die Stufe um 1 bis zur maximalen Stufe der Aufgabe; bei Maximalstufe 0 bleibt die Stufe 0.
  - Benachrichtigungston: Stufe 0 = normaler Kanal, ab Stufe 1 = hoher Kanal; ab Stufe 4 dauerhaft (ongoing).
  - TTS: spricht nur, wenn Kanal TTS gewählt **und** der globale TTS-Schalter aktiv ist; Text wird je Stufe dringlicher.
  - Vibration: Intensität `max(1, Stufe)` bei gewähltem Vibrations-Kanal (Stufe 0 → 1), 0 = aus.
  - Vollbild: ab Stufe 3, nur mit Kanal Vollbild und erteilter Systemfreigabe (`canUseFullScreenIntent`, Android 14+).
  - Overlay: ab Stufe 4, nur mit Kanal Overlay und erteilter Berechtigung „Über anderen Apps anzeigen“.
  - Geofence: zusätzlicher Auslöser beim **Betreten** des Kreises (Radius 50–5000 m, kein Initial-Trigger beim Speichern); bei Eintritt wird die Erinnerung sofort fällig, sofern nicht bereits aktiv, und durchläuft danach Ruhezeiten-/Abhängigkeitsprüfung und Eskalation.
- **Ruhezeiten**: global (Standard 22:00–07:00) oder pro Aufgabe eigene Zeiten oder aus. Über Mitternacht erlaubt; Start = Ende bedeutet keine Ruhezeit. Fällt eine fällige Erinnerung in die Ruhezeit, wird sie auf das Ende der Ruhezeit verschoben (ohne Stufenerhöhung).
- **Abhängigkeiten**: Eine Voraussetzung gilt als erfüllt, wenn sie eine erledigte einmalige Aufgabe ist oder eine wiederkehrende Aufgabe mindestens einmal erledigt wurde (`lastCompletedAt != null`). Nicht erfüllte Abhängigkeiten verschieben den Versuch um 15 Minuten; wird eine Voraussetzung erledigt, werden wartende abhängige Erinnerungen sofort neu geplant. Zyklen (auch Selbstbezug) werden beim Speichern abgelehnt.

### Alltagsroutinen-Erinnerungen

- **Kategorienwerte (Standard):** sieben Kategorien mit `(Wochenstunden, Standarddauer)`: Aufräumen (4 h, 30 Min), Spülen (3 h, 20 Min), Wäsche (3 h, 45 Min), Sortieren & Aussortieren (2 h, 60 Min), Papierkram (2 h, 30 Min), Kind (20 h, 120 Min), Freizeit (10 h, 60 Min); Summe 44 h/Woche. Alle Werte sind editierbar; Standardkategorien sind nicht löschbar.
- **Zeitpunkt:** `Erinnerungszeitpunkt = geplanter Routinentag um Startminute − Vorlauf` in lokaler Zeitzone. Vorlauf = 0/5/10/15/30/60/120/240 Min; andere Zahlenwerte (v. a. aus der Spracheingabe) werden auf den nächstliegenden unterstützten Wert gerundet. Ein großer Vorlauf rollt auf den Vortag (z. B. 01:00 mit 240 Min → 21:00 des Vortags). Bei Zeitzonenwechsel werden wartende, nicht aufgeschobene Erinnerungen aus `reminderDay`, `startMinute` und Vorlauf in der neuen Zeitzone neu berechnet (aufgeschobene „Später“-Termine behalten ihren absoluten Zeitpunkt).
- **Nächste Erinnerung:** erster geplanter Tag (Suche max. 370 Tage), dessen Erinnerungszeitpunkt strikt nach „jetzt“ liegt. Nach einem Check-in/„Erledigt“ für Tag D wird strikt nach D gesucht (`afterEpochDayExclusive = D`), damit derselbe Tag nicht erneut auslöst.
- **Kulanz:** Ein Alarm, der höchstens 5 s zu früh kommt, wird auf den exakten Zeitpunkt nachgeplant. Ist der Zeitpunkt mehr als 4 h überschritten (z. B. Gerät war aus), wird die Erinnerung übersprungen und der nächste Termin geplant.
- **Ruhezeiten:** Es gelten ausschließlich die globalen Ruhezeiten aus den Einstellungen (keine rutinenspezifische Überschreibung). Fällt der Zustellzeitpunkt in die Ruhezeit, wird auf deren Ende verschoben; die Eskalationsstufe bleibt unverändert.
- **Kanäle:** Benachrichtigung ist immer aktiv (Basis für Aktionen); optional Sprachansage (nur bei aktivem globalem TTS-Schalter), Vibration, Vollbild (ab Stufe 3 und mit Systemfreigabe) und Overlay (ab Stufe 4 und mit Berechtigung). Geofence wird für Routinen entfernt (`ReminderChannels.normalizeRoutine`). Benachrichtigungs-IDs liegen bei `2.000.000.000 + routineId mod 1.000.000` und kollidieren nicht mit Aufgaben-IDs (max. 1.999.999.999) oder Glukose-Alarmen (`2.100.000.001`).
- **Eskalation:** identische Tabelle wie Aufgaben: „Später“ wartet je nach Stufe 0–5 `[10, 5, 3, 2, 1, 1]` Minuten und erhöht die Stufe um 1 bis `maxEscalation` (0–5, Standard 3); Vibrationsintensität `max(1, Stufe)`; Vollbild ab Stufe 3; Overlay ab Stufe 4. „Später“ plant `jetzt + Verzögerung` und setzt `isReminderActive=false`; „Erledigt“ legt ein Check-in für `reminderDay` an, bricht Alarm und Overlay ab und plant den nächsten Termin. Die globale TTS- und Ruhezeitlogik wird geteilt.
- **Check-in-Abgleich:** Manuelles Abhaken ist nur für heute und vergangene Tage erlaubt. Ein Check-in für den `reminderDay` beendet einen laufenden oder wartenden Alarm und plant den nächsten Tag; Abwählen eines Check-ins plant ab jetzt neu (Stufe 0). Wird eine Erinnerung fällig und existiert bereits ein Check-in für ihren Tag, wird sie verworfen und der nächste Tag geplant. „Erledigt“ ist nur für einen aktiven Alarm (`isReminderActive=true`) wirksam; doppelte oder veraltete „Erledigt“-Aktionen (z. B. nach „Später“ oder Check-in) sind No-Ops und verbrauchen keinen späteren Tag. „Später“ prüft denselben aktiven Zustand; die Mutex-geführte Zustandsmaschine verhindert Doppelauslösung, ein Alarm ist nur einmal aktiv und wird erst nach „Später“ wieder fällig.
- **Auslösung/Wiederherstellung:** AlarmManager (exakt, sonst ungenau) plus 15-Minuten-WorkManager-Watchdog (`fireDueRoutineReminders`), der fällige wartende Erinnerungen auslöst und zukünftige wartende Alarme erneut setzt. Beim App-Start (`RescheduleWorker`, z. B. nach Android-Backup-Wiederherstellung oder Force-Stop), nach Neustart/Update/Zeitänderung (`RescheduleWorker`) werden aktive Erinnerungen erneut zugestellt (mit Ruhezeitprüfung; bereits sichtbare Benachrichtigungen werden nicht wiederholt), fällige wartende Erinnerungen ausgelöst oder weitergerollt und zukünftige neu geplant. Ein Tipp auf die Benachrichtigung öffnet den Tab „Alltag“.

### Glukose, Statistik & Alarme

- **Umrechnung & Speicherung**: Alle Werte werden kanonisch in mg/dL gespeichert. Anzeige wahlweise in mg/dL (ganzzahlig gerundet) oder mmol/L (1 Nachkommastelle, `mmol/L = mg/dL ÷ 18,0182`). Plausibler Bereich: 20–600 mg/dL (ca. 1,1–33,3 mmol/L); manuelle Eingaben und CSV-Zeilen außerhalb werden abgelehnt bzw. übersprungen.
- **Klassifikation** gegen die einstellbaren Grenzen (Standard `54 / 70 / 180 / 250 mg/dL`): `Wert < kritisch niedrig` → kritisch niedrig; `< Ziel von` → niedrig; `> Ziel bis` → hoch; `> kritisch hoch` → kritisch hoch; sonst Zielbereich (Grenzen 70 und 180 zählen inklusiv zum Zielbereich). Einstellbare Wertebereiche: kritisch niedrig 35–100, Ziel von 45–150, Ziel bis 120–350, kritisch hoch 180–450 mg/dL, strikt aufsteigend; Wiederholung 5–240 Minuten.
- **Auswertung** (Fenster 7/14/30 Tage ab jetzt): Zeit im Zielbereich = Anteil Status „Zielbereich“; unter Ziel = niedrig + kritisch niedrig; über Ziel = hoch + kritisch hoch; Durchschnitt, Minimum, Maximum. **GMI** = `3.31 + 0.02392 × mittlerer Glukose (mg/dL)` in Prozent, nur ab 12 Messwerten im Zeitraum, ausdrücklich Schätzwert und kein Labor-HbA1c.
- **Trend**: Rate = Δ mg/dL ÷ Minuten zwischen den beiden neuesten Werten, nur bei Abstand 0 < Δt ≤ 90 Min; ≥ 2 steigt stark (↑↑), ≥ 1 steigt (↗), ≤ −1 fällt (↘), ≤ −2 fällt stark (↓↓), sonst stabil (→).
- **Alarmlogik** (reine Funktion `GlucoseAlarmEvaluator`): Nur frische Werte mit Alter ≤ 30 Min (5 Min Zukunftstoleranz) lösen aus. Eine Episode bleibt aktiv, bis der Wert die Zielgrenze um 5 mg/dL wieder überschreitet (niedrig: `≥ Ziel von + 5`, hoch: `≤ Ziel bis − 5`), damit Werte an der Grenze nicht flattern. Innerhalb derselben Episode alarmiert eine Verschärfung (niedrig → kritisch niedrig bzw. hoch → kritisch hoch) sofort; sonst wird nach `Wiederholung` Minuten erneut erinnert. „Bestätigen“ löscht die Benachrichtigung und startet den Cooldown neu. Alte Werte (z. B. historischer CSV-Import oder erster Health-Connect-Abgleich) lösen keinen Alarm aus; Alarme sind standardmäßig aus und werden erst nach Aktivierung in den Einstellungen geprüft. Wird der neueste Wert gelöscht, wird der Alarmzustand neu bewertet: Ein verbleibender frischer Wert alarmiert ggf. mit seinem Wert erneut, andernfalls werden Zustand und Benachrichtigung entfernt. Die Frischeanzeige wird bei geöffnetem Bildschirm alle 30 Sekunden aktualisiert.
- **Health-Connect-Abgleich**: nur lesend, nur `BloodGlucoseRecord`; erster Abgleich liest die letzten 29 Tage, danach ab `max(jetzt − 28 Tage, letzter Sync − 6 Stunden)` bis jetzt (Sicherheitsabstand zur 30-Tage-Grenze ohne History-Berechtigung). Dedupe über `hc:<metadata.id>`; CSV-Dedupe über SHA-256 aus Zeitstempel, mg/dL und Notiz. Der Worker läuft frühestens alle 15 Minuten und nur, wenn automatische Synchronisierung aktiv, Lesezugriff erteilt und – falls von der Health-Connect-Version unterstützt – Hintergrundzugriff erlaubt ist. Im Vordergrund gleicht die App automatisch ab, wenn automatische Synchronisierung aktiv und Lesezugriff erteilt ist: beim App-Start bzw. bei Rückkehr in den Vordergrund, beim Öffnen oder Zurückkehren zum Diabetes-Bildschirm und dort alle 60 Sekunden, solange er sichtbar ist. Automatische Abgleiche laufen höchstens einmal pro 30 Sekunden und sind gegen parallele Läufe abgesichert; manuelles „Jetzt synchronisieren“ ist davon unabhängig. Die Regeln liegen in `HealthConnectSyncPolicy` und sind durch Unit-Tests abgedeckt. Es werden keine Daten in Health Connect geschrieben und keine History-Berechtigung (> 30 Tage) angefordert.
- **CSV-Format**: Export als UTF-8 mit BOM, Semikolon-getrennt: `Zeitpunkt;Glukose;Einheit;Notiz` (Zeitpunkt `yyyy-MM-dd HH:mm:ss` in lokaler Zeit, Einheit der aktuellen Anzeige, mmol/L mit 1 Nachkommastelle). Import akzeptiert `;`, `,` oder Tab, optional mit Header, ISO- oder deutsche Datumsangaben, getrennte Datums-/Zeitspalten sowie mg/dL oder mmol/L aus Einheitsspalte, Wert-Suffix oder Header. Zeilen ohne erkennbare Einheit werden bewusst übersprungen (keine Heuristik, um Fehlumrechnungen zu vermeiden); maximal 2 MB. Das Trennzeichen wird über die Spaltenkonsistenz mehrerer Zeilen bestimmt (bei Gleichstand `;` vor Tab vor `,`, damit Tab-Dateien mit Dezimalkomma nicht als Komma-CSV gelten). Als Kopfzeile gilt die erste Zeile nur, wenn sie weder einen lesbaren Zeitstempel noch einen numerischen Glukosewert enthält; Notizen wie „Wert“ oder „Notiz“ in einer headerlosen Datei werden daher nicht als Header missdeutet.

### Spracheingabe (Beispiele)

- **Aufgabe:** „Wäsche waschen 45 Minuten morgen 18 Uhr Kategorie Wäsche Priorität hoch“, „Aufräumen jeden Samstag 30 Minuten“, „Steuerunterlagen alle 3 Wochen 2 Stunden nur werktags“, „Zimmer aufräumen täglich 20 Minuten zwischen 16 und 18 Uhr“, „Hecke schneiden KW 10 bis 14“, „Fenster putzen nur am Wochenende 60 Minuten“, „Bericht schreiben #arbeit 90 Minuten“.
  - Zahlen als Ziffern oder Wörter („eine Stunde“, „halbe Stunde“, „2,5 Stunden“), Dauer wird auf 5–600 Min begrenzt.
  - Datum: heute / morgen / übermorgen / `TT.MM.(JJJJ)` / „am 5. März“ / „nächsten Montag“ / „in 3 Tagen“ / „in 2 Wochen“.
  - Uhrzeit: „18 Uhr“, „18:30“, „18 Uhr 30“; ohne Datum heute, falls die Zeit noch bevorsteht, sonst morgen.
  - Kategorie: explizit „Kategorie X“ oder erster Treffer eines Kategorienamens im Text (der Titel bleibt erhalten).
- **Alltagsroutine:** „Zähne putzen täglich 7 Uhr 5 Minuten Erinnerung 10 Minuten vorher“, „Wäsche waschen montags und donnerstags 8:30 Uhr 45 Minuten Kategorie Wäsche“, „Aufräumen werktags 17:30 Uhr 15 Minuten mit Sprachansage und Vollbild Eskalation 4“, „Müll rausbringen jeden Dienstag 18 Uhr ohne Erinnerung“, „Meditieren täglich 20 Minuten mit Vibration Erinnerung halbe Stunde vorher“, „Lesen jeden Tag 30 Minuten Erinnerung 2 Stunden vorher“.
  - Tage: „täglich“/„jeden Tag“/„alle Tage“, „werktags“/„montags bis freitags“, „Wochenende“/„samstags und sonntags“ oder einzelne Wochentage (auch Listen wie „montags und donnerstags“).
  - Startzeit: „um 7“, „7 Uhr“, „7 Uhr 30“, „7:30 Uhr“; Dauer wie bei Aufgaben (5–600 Min).
  - Kategorie: „Kategorie X“ oder Kategoriename im Text; Vorlauf: „N Minuten vorher“ (auf den nächstliegenden Wert aus 0/5/10/15/30/60/120/240 gerundet), „halbe Stunde vorher“ (30), „viertel Stunde vorher“ (15), „N Stunden vorher“ (gerundet, max. 240 Min); „Erinnerung an/aus“, „ohne Erinnerung“, „pünktlich“, „mit Erinnerung“.
  - Kanäle: „Vibration“/„vibrieren“, „Sprachansage“/„Ansage“/„vorlesen“/„TTS“, „Vollbild“, „Overlay“, „ohne/keine Vibration“; Eskalation: „Eskalation 4“, „Stufe 4“, „maximale Stufe 4“ (0–5). Nicht erkannte Angaben bleiben leer und werden im Editor mit den Standardwerten vorbelegt; ohne Titel wird „Neue Routine“ vorgeschlagen.
- **Zeitraum / Start:** „März 2026“, „Q2 2026“, „im 2. Quartal“, „drittes Quartal 2025“, „KW 10 bis 20“, „nächste Woche“, „übernächste Woche“, „nächstes Jahr“, „ganzes Jahr“, „nächsten Monat“, „ab KW 40“, „im März 2027“.
- **Umfang der Spracheingabe:** Aufgaben (Name, Dauer, Kategorie, Priorität, Wiederholung, Zeitfenster, Erinnerungsdatum/-zeit, Startdatum, Schlagwörter), Alltagsroutinen (siehe oben), Planung (Zeitraum und Startpunkt). Die Erkennung nutzt den System-Dienst `de-DE`; es werden keine Audiodaten gespeichert oder übertragen. Ohne verfügbare Spracherkennung öffnen die Mikrofon-Buttons einen Eingabedialog mit demselben Parser (im Alltag-Header mit Routine-Fallback-Hinweis).

---

## Berechtigungen

| Berechtigung | Zweck | Verhalten ohne Freigabe |
|---|---|---|
| `POST_NOTIFICATIONS` | Benachrichtigungen (Android 13+) | Keine Benachrichtigungen; andere Kanäle (TTS/Vibration, sofern berechtigt) bleiben möglich |
| `SCHEDULE_EXACT_ALARM` | Punktgenaue Alarme (Android 12+) | Ungenaue Alarme + 15-Minuten-Watchdog |
| `USE_FULL_SCREEN_INTENT` | Vollbild ab Stufe 3 (Android 14+) | Nur Benachrichtigung |
| `SYSTEM_ALERT_WINDOW` | Overlay ab Stufe 4 | Kein Overlay |
| `ACCESS_FINE/COARSE_LOCATION`, `ACCESS_BACKGROUND_LOCATION` | Geofence | Kein Geofence; Standort bleibt lokal |
| `RECEIVE_BOOT_COMPLETED` | Wiederherstellung nach Neustart | Erinnerungen erst nach erneutem Öffnen |
| `VIBRATE`, `WAKE_LOCK`, `FOREGROUND_SERVICE(_SPECIAL_USE)` | Vibration, Aufwecken, Overlay-Dienst | – |
| `android.permission.health.READ_BLOOD_GLUCOSE` | Blutzuckerwerte aus Health Connect lesen (nur lesend) | Keine Health-Connect-Werte; manuelle Eingabe und CSV bleiben möglich |
| `android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND` | Optionaler Hintergrundabgleich für Glukose-Alarme (nur wo Health Connect das Feature unterstützt) | Automatischer Abgleich nur im Vordergrund (App geöffnet), sonst manuell; automatische Alarme entsprechend eingeschränkt |
| Dokumentenscan (Kamera) | Post scannen | Keine App-Berechtigung nötig: Der ML-Kit-Scanner läuft in Google Play-Diensten und bringt seine Kamera-Oberfläche mit; der Rückfall nutzt den Systemkamera-Intent (`ACTION_IMAGE_CAPTURE`) über einen FileProvider. `CAMERA` ist nicht im Manifest. |

**Health Connect**: Die App deklariert die Health-Connect-Berechtigungen im Manifest, eine `<queries>`-Deklaration für `com.google.android.apps.healthdata` (Android 13 und älter) sowie die Pflicht-Activity `HealthConnectRationaleActivity` inklusive `ViewPermissionUsageActivity`-Alias für die Datenschutz-/Zweckseite (Android 14+). Die Berechtigungen werden erst im Diabetes-Bildschirm über den Health-Connect-Berechtigungsdialog angefragt. Health Connect wird nur gelesen, nie beschrieben; Voraussetzung ist Android 9+ (auf Android 14+ Teil des Systems, auf älteren Geräten mit installierter/aktualisierter Health-Connect-App) und eine Sensor-/Glukose-App, die Werte dorthin schreibt. Es gibt keine direkte NFC-/Bluetooth-Anbindung an Sensoren: Die Protokolle gängiger CGM-Systeme sind herstellerspezifisch und nicht öffentlich spezifiziert; direkte Treiber wären ohne echte Sensoren nicht sicher testbar und würden die App zudem als Teil eines Medizinprodukts angreifbar machen. Health Connect ist deshalb die native Sensorschnittstelle. Automatische Abgleiche laufen im Vordergrund (App geöffnet) automatisch und mit Hintergrundberechtigung über WorkManager frühestens ca. alle 15 Minuten; sie sind kein Echtzeit-CGM-Alarm. Ohne Hintergrundberechtigung (oder wenn die Health-Connect-Version das Feature nicht unterstützt) wird automatisch abgeglichen, solange die App geöffnet ist, oder manuell.

Die App fordert die Benachrichtigungsfreigabe beim ersten Start an; alle weiteren Rechte werden in **Einstellungen → Berechtigungen & Zuverlässigkeit** mit Status und Direktaktion erklärt und geöffnet.

Hinweis: Die eingebundenen Play-Services-/ML-Kit-Bibliotheken deklarieren in ihren AAR-Manifesten `ACCESS_NETWORK_STATE` und `INTERNET`. `INTERNET` wird per `tools:node="remove"` im App-Manifest aus dem zusammengeführten Manifest entfernt; `ACCESS_NETWORK_STATE` verbleibt als normale Play-Services-Berechtigung. Das zusammengeführte Manifest und die finale Release-APK wurden geprüft: kein `INTERNET`, kein `CAMERA`. Der vollständige Dokumentenscanner setzt Google Play-Dienste voraus (das Modul wird von Play-Diensten bereitgestellt); die Texterkennung nutzt ein gebündeltes Modell und läuft ohne Netzwerk. Ohne Play-Dienste steht der Systemkamera-Rückfall für Einzelfotos zur Verfügung (weitere Seiten über „Weitere Seiten scannen“).

---

## Tests

`./gradlew testDebugUnitTest` – **191 Tests, alle grün** (JUnit 4). Für das Desktop-Modul: `./gradlew :desktop:test` – **209 Tests, alle grün** (dieselben 191 Domain-Tests + 18 Store-Tests):

| Testklasse | Schwerpunkte |
|---|---|
| `PeriodTest` | ISO-Wochen/53-Wochen-Jahre, Jahreswechsel, Quartale, Monat-über-Donnerstag-Regel, `WeekListParser` |
| `RecurrenceCalculatorTest` | einmalig, täglich, wöchentlich, alle N Wochen, monatlich (Monatsende, Wochenend-Verschiebung), quartalsweise, jährlich (29.02.), KW-Filter jahresübergreifend, nächster Termin |
| `PlanningEngineTest` | Ampelgrenzen 79,99 / 80 / 100 / 101 %, Kategorieüberlast bei freier Gesamtkapazität, Rot-Vorschlag (Zusatzzeit, Verschieben, Verlängerung, Zerlegen, dauerhafte Überlast, 0-Stunden-Kategorie), Hinweise, Modus B (100-%-Grenze, Minimalität, KW-Constraints, Jahreswechsel, Horizont, alle Infeasible-Gründe) |
| `EscalationPolicyTest` | Aufschubtabelle, Stufensteigerung und Kappung, Kanäle, TTS-Master, Vibrationsintensität, Vollbild ab 3, Overlay ab 4, Berechtigungsprüfung, Kanal-Normalisierung |
| `QuietHoursTest` | Tages- und Mitternachtsfenster, Start = Ende, Berechnung des Ruhezeit-Endes, Auflösung global/eigen/aus |
| `DependencyRulesTest` | Zyklenerkennung (direkt/indirekt/Selbstbezug), Erfüllung einmalig/wiederkehrend, fehlende Voraussetzungen |
| `VoiceParserTest` | Aufgaben-, Zeitraum- und Start-KW-Befehle, Zahlenwörter/Dauern, Datum/Uhrzeit, KW-Listen, Prioritäten, Fallbacks; Routinebefehle (Tage, Startzeit, Dauer, Kategorie, Erinnerung an/aus, Vorlauf inkl. halber/viertel Stunde, Stunden-Kappung und Rundung auf unterstützte Werte, Kanäle, Eskalation, Fallback-Titel) |
| `RhythmCalculatorTest` | Wochentage als Bitmaske, Wochenstart, Serien (heute offen, verpasster geplanter Tag, Werktags-/Wochenend-/Mo-Mi-Fr-Routinen), Wochenstatistik, Zukunftswerte |
| `RoutineReminderCalculatorTest` | Vorlauf-Optionen und Rundung auf unterstützte Werte, Erinnerungszeitpunkt inkl. Vortag bei Mitternachtsüberlauf, nächste Erinnerung, 4-h-Kulanz, 5-s-Früh-Toleranz, Check-in-Tag ausschließen, Suchhorizont |
| `DocumentDueRulesTest` | Dokument-Fälligkeit: offene vs. geschlossene Status, fällig heute, überfällig, Sammlung „fällig“ (heute oder überfällig), Null- und Zukunftsdatum (4 Tests) |
| `TodayOverviewCalculatorTest` | Heute-Übersicht: Aufgaben-Zählung und Sortierung (aktiv, überfällig, heute, Priorität), Begrenzung mit Gesamtzahl, Routine-Check-ins und offene Routinen, Post-Zählung (heute/überfällig, erledigt/archiviert ignoriert), Grenzfälle für einmalig erledigt/fällig/überfällig, Kopiername (8 Tests) |
| `DefaultCategoriesTest` | sieben Standardkategorien mit Namen, Icons, Farben, Wochenstunden und Standarddauern; Summe 44 h/Woche |
| `DocumentUtilsTest` | Titelvorschlag aus OCR (erste brauchbare Zeile, Kürzung, Fallback), Tag-Parsing (Trenner, `#`, Duplikate, Grenzen), OCR-Text zusammenführen |
| `DiabetesDomainTest` | Einheitenumrechnung mg/dL ↔ mmol/L, Eingabevalidierung, Grenzwertvalidierung, Statusklassifikation inkl. Zielgrenzen, Frischefenster, Trendberechnung, TIR/TBR/TAR/Min/Max/Mittelwert/GMI (inkl. Mindestanzahl), Alarmlogik (aus/stale, niedrig/hoch/kritisch, Cooldown, Verschärfung, Hysterese beidseitig), CSV-Parsing (Semikolon/Komma/Tab inkl. Dezimalkomma, deutsche und ISO-Zeitstempel, getrennte Datum/Zeit-Spalten, Header/Headerlos inkl. Notiz mit Header-Wörtern, Quoting, fehlende Einheiten, ungültige Werte), CSV-Export-Roundtrip, Dedupe-ID |
| `HealthConnectSyncPolicyTest` | Vordergrund- und Hintergrundregeln für Health-Connect-Abgleiche: Mindestintervall, erster Abgleich, zurückgestellte Uhr, fehlende Berechtigung, Auto-Sync aus, Hintergrundberechtigung nur bei unterstütztem Feature (10 Tests) |
| `DesktopStoreTest` (Modul `:desktop`) | lokaler JSON-Store: Persistenz-Roundtrip, Kategorie-Regeln, Aufgabenvalidierung/einmalig/wiederkehrend/Filter/Duplizieren, Schritte (Validierung, Abschluss, Zurücksetzen, Duplizieren), Abhängigkeiten (Zyklusprüfung, Löschbereinigung, Erinnerungs-Sperre und Auslösen), Erinnerungen mit Ruhezeiten und Snooze, Routinen/Check-ins, Dokumentfilter, Pläne mit `PlanningEngine`, Glukose/CSV/Statistik/Einstellungen/Alarmzustand, Einstellungen/Backup inkl. Dunkelmodus und Legacy-JSON, Schutz korrupter Datendateien, Ablehnung ungültiger Sicherungen (18 Tests) |

Nicht enthalten: Instrumentierte UI-/Gerätetests und Emulator-Läufe (in der Build-Umgebung stand kein Emulator/Gerät zur Verfügung). Die Compose-Oberfläche wurde daher nicht visuell geprüft; Build und Unit-Tests ersetzen keinen Gerätetest von Berechtigungsdialogen, Alarmen, Vollbild, Overlay und Geofence. Ebenso ungetestet auf echter Hardware: die Heute-Übersicht auf dem Planer-Tab (Kacheln, Navigation zu Aufgaben/Alltag/Post, direktes Abhaken von Aufgaben und Routinen, Minuten-Ticker und Tageswechsel), die Fälligkeitsfilter der Post-Liste (Fällig/Überfällig mit Zählern), der Überfällig-Filter und die Überfällig-Chips der Aufgabenliste, das Duplizieren von Aufgaben im Editor, die Wiederherstellung von Aufgaben-Erinnerungen beim App-Start inklusive Überspringen bereits sichtbarer Benachrichtigungen, die neuen Routinerinnerungen (Alarmauslösung, Benachrichtigungsaktionen, Vollbild-/Overlay-Karten für Routinen, Navigation aus der Benachrichtigung, Ruhezeitverschiebung, Neustart-Wiederherstellung, Watchdog, Spracheingabe-Editor im Alltag-Header, Layout des erweiterten Routine-Editors), die Room-Migration 3→4 (nur SQL-Abgleich mit den exportierten Schemas 3 und 4), die Room-Migrationen 1→2 und 2→3 (nur SQL-Abgleich mit den exportierten Schemas 2 und 3), ML-Kit-Dokumentenscanner (Google Play-Dienste), Systemkamera-Rückfall mit FileProvider, On-Device-OCR, Zoom-Viewer sowie das gesamte Diabetes-Modul auf Gerät: Health-Connect-Verbindung und Berechtigungsdialoge (inklusive Hintergrundzugriff und Rationale-Seite), periodischer Sync-Worker, automatische Vordergrund-Abgleiche (App-Start, Rückkehr zum Bildschirm, 60-s-Takt), Alarmbenachrichtigungen mit Ton/Vibration/„Bestätigen“, Reaktion auf Benachrichtigungs-Taps, CSV-Dateiauswahl über SAF und die Darstellung von Kurve/Statistik/Dialogen. Für die Windows-Version wurde die Swing-Oberfläche nicht gestartet und `ZeitPlaner.exe` nicht unter Windows ausgeführt (Details im Abschnitt „Windows-Version (Desktop)“).

---

## Getroffene Annahmen (ursprünglicher Prompt war ab „Berechnungsformel“ abgeschnitten)

Der Auftragstext endete nach der Überschrift „Berechnungsformel (dokumentieren & testen):“. Alle folgenden Punkte waren nicht spezifiziert und wurden bewusst, dokumentiert und testbar festgelegt:

1. **Kapazität pro Kategorie** statt eines gemeinsamen Zeitbudgets; die Gesamtauslastung folgt der Formel Σ Bedarf ÷ Σ verfügbare Zeit, berücksichtigt aber nur Kategorien mit gewählten Aufgaben. Die Gesamtampel ist die schlechteste Kategorie bzw. die Gesamtauslastung.
2. **Ampelgrenzen** exakt: < 80 % grün, 80–100 % gelb, > 100 % rot; 100 % ist noch gelb („Machbar, aber knapp“).
3. **Modus B** akzeptiert jeden Zeitraum ohne Überlast (grün oder gelb) als realistisch; Suchhorizont 1–53 Wochen; KW-Constraints einmaliger Aufgaben müssen als Bedingung erfüllt sein, nicht nur als Hinweis.
4. **Monatsfenster** über die Donnerstag-Regel (ISO-Wochenbesitz) und **Quartale** mit 13 Wochen bzw. KW 40–Jahresende.
5. **Einmalige Aufgaben** zählen im Modus-A-Zeitraum immer mit 1 Ausführung (mit Hinweis bei abweichender KW); abgeschlossene einmalige Aufgaben sind aus Planung und Auswahl ausgeschlossen, wiederkehrende bleiben auch nach Erledigung einer Ausführung offen.
6. **Wiederholungen** verschieben wöchentliche und längere Rhythmen um maximal 6 Tage auf den nächsten erlaubten Wochentag bzw. das Wochenende; täglich filtert nur.
7. **Standardkategorien** haben Standard-Wochenstunden (4/3/3/2/2/20/10 h) und Standarddauern (30/20/45/60/30/120/60 Min); sie sind editierbar, aber nicht löschbar; eigene Kategorien nur löschbar, wenn keine Aufgabe zugeordnet ist.
8. **Kanäle**: Benachrichtigung ist bei jeder nicht-leeren Kanalauswahl immer aktiv (Basis für Aktionen), die übrigen Kanäle sind echtes Opt-in. TTS hat zusätzlich einen globalen Master-Schalter.
9. **Eskalationsmechanik**: Aufschubtabelle `[10, 5, 3, 2, 1, 1]` Minuten, Stufe +1 pro Aufschub bis zur Aufgaben-Maximalstufe, Vibrationsintensität `max(1, Stufe)`, Vollbild ab Stufe 3, Overlay ab Stufe 4, TTS auf allen Stufen bei gewähltem Kanal.
10. **Abhängigkeiten** gelten als erfüllt, sobald eine einmalige Voraussetzung erledigt ist oder eine wiederkehrende Voraussetzung mindestens einmal erledigt wurde; offene Erinnerungen warten und werden bei Erledigung sofort neu geplant.
11. **Spracheingabe** nutzt die System-Spracherkennung (`de-DE`) und einen deterministischen deutschen Parser; bei fehlender Erkennung erscheint ein Texteingabe-Fallback. Der Umfang umfasst Aufgaben, Planung (Zeitraum/Startpunkt) und seit 1.2.0 auch Alltagsroutinen inklusive Erinnerungsvorlauf, Kanälen und Eskalationsstufe; nicht erkannte Felder bleiben im Editor auf Standardwerten.
12. **Speicherung/Backup**: lokale Room-Datenbank + DataStore; Android-Auto-Backup ist aktiviert (`allowBackup=true`). Gesichert werden nur Room-Datenbank, DataStore und SharedPreferences (inklusive Routinen, Check-ins und Erinnerungsfeldern); Scan-Bilder sind ausgeschlossen. Es werden keine Daten über das Internet übertragen; es gibt keine `INTERNET`-Berechtigung und keine eigene Cloud.
13. **Signierung**: Release-Builds werden mit einem lokalen, vom Skript erzeugten Keystore signiert (nicht im Repository, Zertifikat `CN=ZeitPlaner, OU=Mobile, O=ZeitPlaner, C=DE`). Das Release-Skript prüft die Signatur mit `apksigner` und bricht bei fehlendem `apksigner`, Debug-Signatur (`CN=Android Debug`) oder unerwartetem Zertifikat ab; eine so fehlerhafte APK wird nicht nach `dist/` übernommen. Ohne `keystore.properties` signiert Gradle lokale Release-Builds nur für lokale Tests mit dem Debug-Schlüssel; diese sind nicht zur Verteilung bestimmt.
14. **Icons**: Kategorie-Icons sind Emoji-Zeichen (System-Emoji-Font); Launcher-Icon und UI-Symbole sind eigene Vektorzeichnungen bzw. Material Icons (Apache 2.0). Die CC-BY-4.0-Attribution steht in `NOTICE`.
15. **Aufgabenschritte**: optional, maximal 30 pro Aufgabe, Titel bis 140 Zeichen, Dauer je 5–600 Min; Schritte haben keine eigenen Erinnerungen. Der letzte offene Schritt schließt die Aufgabe ab; bei wiederkehrenden Aufgaben werden die Schritte für die nächste Ausführung zurückgesetzt, beim Wiederöffnen einer einmalig erledigten Aufgabe ebenfalls. Ein direkter Abschluss per Checkbox bleibt möglich.
16. **Alltagsroutinen**: Name, Tage (Mo–So, mindestens ein Tag), Startzeit 00:00–23:59, Dauer 5–600 Min, optionale Kategorie, Notiz bis 600 Zeichen. Abhaken ist für heute und vergangene Tage erlaubt, für Zukunftstage gesperrt; die Serie zählt aufeinanderfolgende geplante Tage (heute bleibt bis Tagesende offen, verpasste vergangene geplante Tage setzen die Serie auf 0, nicht geplante Tage unterbrechen sie nicht). Seit 1.2.0 sind Erinnerungen pro Routine optional und standardmäßig aus; bestehende Routinen bleiben rein check-in-basiert. Details siehe Abschnitt „Alltagsroutinen-Erinnerungen“ und Annahme 27.
17. **Dokumentenscanner & OCR**: ML Kit Document Scanner im Full-Modus, nur JPEG-Ausgabe, Seitengrenze 20, Galerie-Import erlaubt; jede Seite wird als hochauflösendes JPEG in `filesDir/scans/` gespeichert (die App komprimiert nicht nach; Vorschauen werden nur im Speicher verkleinert). OCR nutzt das gebündelte Latein-Modell (offline, ohne Netzwerk) und ist auf lateinische Schrift begrenzt; Handschrift, kleine Schrift oder schlechte Aufnahmen können unvollständige Texte liefern. Ohne Google Play-Dienste oder Scanner-Modul öffnet der Rückfall die Systemkamera für ein Foto; weitere Seiten lassen sich im Editor ergänzen.
18. **Dokumentenverwaltung**: Fälligkeitsdaten sind rein informativ und erzeugen keine Erinnerungen und keine Verknüpfung zu Aufgaben. Der Titelvorschlag nutzt die erste OCR-Zeile mit mindestens drei Buchstaben/Ziffern (max. 80 Zeichen), sonst „Scan vom TT.MM.JJJJ, HH:MM“. Statuswerte: Neu, Zu erledigen, Wartet, Erledigt, Archiviert. Es gibt keinen PDF-Export. Beim Löschen eines Dokuments oder Entfernens einer Seite werden die zugehörigen Bilddateien gelöscht. Die Scan-Bilder sind nicht in den Backup-Regeln (nur Datenbank, DataStore, SharedPrefs); der OCR-Text und die Metadaten liegen in der Datenbank.
19. **Navigation**: Fünf Bottom-Tabs (Planer, Aufgaben, Alltag, Planen, Einstellungen); der Post-Bereich wird über den Button „Post“ im Aufgaben-Header geöffnet und zeigt dort weiterhin die Bottom-Navigation mit Zurück-Pfeil; der Dokument-Editor blendet die Bottom-Navigation aus. Der Diabetes-Bildschirm wird über die Karte „Glukose & Alarme“ im Tab „Alltag“ geöffnet, blendet die Bottom-Navigation aus und hat einen Zurück-Pfeil; ein Tipp auf eine Glukose-Alarmbenachrichtigung öffnet ihn direkt.
20. **Diabetismanagement-Architektur**: Health Connect dient als primäre Sensor-Brücke (nur lesend), ergänzt um manuelle Eingabe und CSV. Es werden keine proprietären Sensor-BLE-Protokolle (z. B. Libre/Dexcom) implementiert, kein Nightscout und keine Cloud angebunden, weil das `INTERNET` und herstellerspezifische Stacks erfordern würde. Auch NFC-/Bluetooth-Treiber für einzelne Sensoren werden nicht nachgebaut: Die Herstellerprotokolle gängiger CGM-Systeme sind proprietär, teils verschlüsselt und firmwareabhängig; ohne echte Sensoren wären solche Treiber nicht sicher testbar, und direkte Sensorzugriffe mit Glukose-Alarmen bergen ein medizinproduktrechtliches Risiko. Health Connect bleibt daher die Sensorschnittstelle. Nicht jede Sensor-App schreibt nach Health Connect; ohne entsprechende App bleiben manuelle Eingabe/CSV.
21. **Health-Connect-SDK**: `connect-client:1.1.0-alpha08` ist gepinnt, da sie `BloodGlucoseRecord`/`BloodGlucose` enthält und mit `compileSdk 34`/AGP 8.5.2 baut; ein Upgrade auf `1.1.0` stabil würde `compileSdk 36`, AGP ≥ 8.9.1 und eine neuere Gradle-/SDK-Plattform erfordern. Die Vorabversion wird nur für Statusabfrage, Berechtigungsprüfung und paginiertes Lesen verwendet; Fehler werden abgefangen und als Statusmeldung angezeigt.
22. **Glukose-Standardwerte**: kanonische Speicherung in mg/dL, Anzeige standardmäßig mg/dL (umschaltbar auf mmol/L), plausibler Bereich 20–600 mg/dL. Standardgrenzen 54/70/180/250 mg/dL; Alarme standardmäßig **aus**, automatische Synchronisierung standardmäßig **an**, Wiederholung standardmäßig 15 Min. Einstellbare Grenzbereiche 35–100 / 45–150 / 120–350 / 180–450 mg/dL mit strikt aufsteigender Reihenfolge; Wiederholung 5–240 Min.
23. **Alarmverhalten**: nur frische Werte (≤ 30 Min) lösen aus; 5 mg/dL Hysterese; Verschärfung innerhalb einer Episode sofort; Wiederholung nach Cooldown; „Bestätigen“ setzt den Cooldown neu. Benachrichtigung mit hoher Priorität, Alarmton, Vibrationsmuster, öffentlicher Lockscreen-Vorschau und Aktion „Bestätigen“; kein eigener Vollbild-Alarm und keine TTS-Ansage für Glukose (bewusst schlanker gehalten). Bei fehlender Benachrichtigungsberechtigung wird kein Alarm angezeigt; der Diabetes-Bildschirm warnt dann sichtbar.
24. **Health-Connect-Sync**: erster Abgleich letzte 29 Tage, danach `max(jetzt − 28 Tage, letzter Sync − 6 h)`; keine History-Berechtigung für Daten älter als 30 Tage. Paginierung bis 30 Seiten à 1000 Datensätze. Nur Werte 20–600 mg/dL werden übernommen. Automatischer Worker alle 15 Min, wenn aktiviert und Berechtigungen vorhanden; das System kann Läufe verzögern. Zusätzlich gleicht die App im Vordergrund automatisch ab, wenn Auto-Sync aktiv und Lesezugriff erteilt ist (App-Start/Vordergrund, Diabetes-Bildschirm beim Öffnen/Zurückkehren und alle 60 s, solange sichtbar), höchstens einmal pro 30 s; die Regeln liegen in `HealthConnectSyncPolicy`. Löschen in ZeitPlaner löscht keine Health-Connect-Daten; bereits gelöschte Werte können bei späterem Sync erneut erscheinen, sofern sie im Abfragefenster liegen.
25. **CSV**: Export mit BOM und Semikolon, Import erkennt `;`, `,`, Tab, optionale Header und verschiedene Datumsformate; Einheit muss aus Spalte, Wert-Suffix oder Header hervorgehen, sonst wird die Zeile übersprungen. Dateigröße maximal 2 MB. Exportwerte in mmol/L werden auf 1 Nachkommastelle gerundet (Rückimport daher ca. ±0,9 mg/dL). CSV-Import wird nicht als medizinische Datenquelle geprüft; jede Zeile wird nur auf Format und Plausibilitätsbereich validiert.
26. **Medizinische Sicherheit**: ZeitPlaner ist kein Medizinprodukt und gibt keine Dosierungs- oder Therapieempfehlungen. GMI ist ein Schätzwert aus dem Mittelwert (ab 12 Messwerten) und ersetzt kein Labor-HbA1c; Zeit im Zielbereich basiert nur auf lokal gespeicherten Werten. Alarme ersetzen kein zugelassenes CGM-/Sensor-Alarmsystem und keine ärztliche Beratung; bei Beschwerden wird ärztliche Hilfe bzw. im Notfall 112 genannt. Der Text ist im Diabetes-Bildschirm, in der Health-Connect-Rationale und in Alarmtexten sichtbar.
27. **Routinerinnerungen (1.2.0)**: standardmäßig aus, pro Routine opt-in; Vorlauf 0/5/10/15/30/60/120/240 Min (0 = zum Start, Vorlauf darf über Mitternacht in den Vortag reichen); Kanäle Benachrichtigung (immer Basis) plus optional TTS, Vibration, Vollbild, Overlay; Geofence ist ausgeschlossen. Maximale Eskalation 0–5 (Standard 3, Vorbelegung aus dem Einstellungs-Default); „Später“ nutzt die Aufschubtabelle `[10, 5, 3, 2, 1, 1]`, erhöht die Stufe bis zum Maximum, „Erledigt“ setzt ein Check-in für den Routinentag (auch wenn ein großer Vorlauf vor Mitternacht zustellt) und plant den nächsten Tag. Globale Ruhezeiten gelten ohne Stufenerhöhung; verpasste Erinnerungen über 4 h werden übersprungen, höchstens 5 s zu früh werden nachgeplant; manuelle Check-ins für den Erinnerungstag stornieren den Alarm, Abwählen plant ab jetzt neu. Änderungen an Name/Kanälen/Maximalstufe/Kategorie bei laufendem Alarm liefern ihn neu aus; Änderungen an Tagen/Start/Vorlauf/An-aus planen neu; Löschen storniert Alarm, Benachrichtigung, Overlay und TTS. Abwählen eines beliebigen historischen Check-ins lässt aktive oder aufgeschobene Alarme unberührt; nur ein noch bevorstehender, früherer Termin für den abgewählten Tag wird wieder eingeplant. „Erledigt“ wirkt nur bei aktivem Alarm (keine Doppel-Check-ins für Folgetage).
28. **Routine-Migration**: `MIGRATION_3_4` ergänzt acht Spalten mit Defaults (`reminderEnabled=0`, `reminderLeadMinutes=0`, `channels=1`, `maxEscalation=3`, `isReminderActive=0`, `escalationLevel=0`, `reminderAt=NULL`, `reminderDay=NULL`); bestehende Routinen und Check-ins bleiben unverändert. Schema 4 ist exportiert und mit dem Migrations-SQL abgeglichen; ein Geräte-Migrationstest war mangels Emulator nicht möglich.
29. **Spracheingabe Routinen**: Der Parser ist deterministisch und deutsch; er erkennt die in „Spracheingabe (Beispiele)“ dokumentierten Formen. Nicht erkannte Angaben bleiben `null`, damit der Editor Standardwerte setzt; ohne Namen wird „Neue Routine“ vorbelegt. Die Spracherkennung selbst hängt vom System-Dienst ab und kann bei fehlendem Dienst auf den Tastatur-Fallback wechseln; eine Freitext-Interpretation außerhalb der Muster findet nicht statt.
30. **Backup- und Signierregeln (1.2.0)**: Backup umfasst Room-Datenbank (inkl. neuer Routine-Erinnerungsfelder), DataStore und SharedPreferences, aber keine Scan-Bilder; Alarme/WorkManager werden nicht gesichert, sondern lokal neu geplant. Release-Skript verifiziert mit `apksigner`, lehnt Debug-Signatur und fremde Zertifikate ab und entfernt die Kopie aus `dist/` bei Fehlschlag; Keystore und Passwörter bleiben aus Git ausgeschlossen. Release-APKs werden auf fehlende `INTERNET`-/`CAMERA`-Berechtigung geprüft.
31. **Heute-Übersicht, Überfällig-Filter und Duplizieren (1.3.0)**: „Heute“ zeigt höchstens drei Aufgaben (Reihenfolge: aktive Erinnerung, überfällig, heute fällig, dann Erinnerungszeitpunkt und absteigende Priorität) und höchstens drei offene Routinen; die Kachelzahlen zählen alle passenden Einträge (Aufgaben-Kachel: alle heute fälligen und überfälligen Aufgaben). Überfällig bedeutet: offene Aufgabe mit Erinnerungszeitpunkt vor dem heutigen Tagesbeginn in lokaler Zeitzone (einmalig erledigte zählen nie; aktive Erinnerungen zählen als jetzt fällig, nicht als überfällig). Dokumente gelten als fällig bei Fälligkeitsdatum ≤ heute und Status weder Erledigt noch Archiviert. Beim Duplizieren bleiben Kategorie, Beschreibung, Erinnerungskanäle, Abhängigkeiten, Tags und Schrittfolge erhalten; Schritte starten offen, die Kopie ist ungespeichert und erhält erst mit „Speichern“ eine neue ID (ohne Plan-Verknüpfungen des Originals). Der Name endet auf „ (Kopie)“ bzw. „ (Copy)“; liegt der Erinnerungszeitpunkt in der Vergangenheit oder genau auf jetzt, wird er auf das nächste Viertelstunden-Raster verschoben (ab 23:45 auf den Folgetag 00:00).
32. **Direktes Abhaken, Heute-Ticker und Post-Fälligkeitsfilter (1.4.0)**: Die Heute-Karte besitzt einen eigenen ViewModel-Zustand (`TodayViewModel`) und aktualisiert sich über einen Minuten-Ticker; der Jahresplaner wird nur noch durch Aufgaben- und Plandaten neu berechnet. Ein Abhaken auf der Heute-Karte schließt eine einmalige Aufgabe bzw. verbucht bei einer wiederkehrenden Aufgabe die aktuelle Ausführung und plant den nächsten Termin; die Abschlussweiche liegt zentral in `TaskRepository.completeTask`, und ein Schutz gegen Doppeltipps verhindert das Überspringen mehrerer Ausführungen. Die Post-Kachel öffnet die Post-Liste direkt mit dem Filter „Fällig“, wenn heute oder überfällige Dokumente vorhanden sind. In der Post-Liste bedeuten „Fällig“ = offen und Fälligkeitsdatum heute oder früher, „Überfällig“ = offen und Fälligkeitsdatum vor heute; erledigte und archivierte Dokumente zählen nie mit. Status-, Fälligkeits- und Suchfilter wirken zusammen; die Zähler beziehen sich auf alle Dokumente unabhängig von Suche und Filtern. Auch die Post-Liste nutzt den Minuten-Ticker und wechselt damit spätestens nach einer Minute in den neuen Tag.

33. **Release 1.4.1**: Das Release bündelt die automatischen Vordergrund-Abgleiche für Health Connect (Details siehe Annahme 24) und die portable Windows-Version (eigenes lokales JSON-Backup, keine Übernahme der Android-Datenbank; bewusste Grenzen siehe Abschnitt „Windows-Version (Desktop)“). Release-APK: `dist/ZeitPlaner-v1.4.1-release.apk` (versionCode 6, versionName 1.4.1); Windows-Paket: `dist/ZeitPlaner-v1.4.1-windows-x64.zip`.
34. **Release 1.5.0**: Die Windows-Version ergänzt Aufgabenschritte (max. 30, 5–600 Min, Fortschritt, „Schritt fertig“, letzter Schritt schließt die Aufgabe), Aufgaben-Abhängigkeiten (Zyklusprüfung, Erinnerungs-Sperre, Auslösen abhängiger Erinnerungen, Bereinigung beim Löschen) und einen in der JSON-Datei gespeicherten Hell-/Dunkelmodus; ältere JSON-Dateien bleiben mit leeren Schritten/Abhängigkeiten und hellem Standard lesbar. Android erhält den Versionssprung auf 1.5.0 (versionCode 7). Geprüft: 191 Android-Tests und 209 Desktop-Tests (191 Domain + 18 Store) ohne Fehler, APK-Signatur und Berechtigungen (kein `INTERNET`/`CAMERA`), ZIP-Selbsttest, PE-Header, eingebettetes JAR und ZIP-Integrität. Release-APK: `dist/ZeitPlaner-v1.5.0-release.apk` (45.687.452 Bytes, SHA-256 `afaf3edd134a7c5ae1519a0ed4ebaa60b45c253419a991014af601e03c389750`); Windows-Paket: `dist/ZeitPlaner-v1.5.0-windows-x64.zip` (51.231.243 Bytes, 387 Dateien, SHA-256 `38db8950680acac292457a8e5df6357ae01eda1365986019b3176bd48f42b47a`).

---

## Lizenzen

- Code: **MIT** – siehe [LICENSE](LICENSE)
- Icons: **CC BY 4.0** für die ZeitPlaner-Icons, **Apache 2.0** für Material Icons – siehe [NOTICE](NOTICE)
- ML Kit Document Scanner & Text Recognition: **Google APIs Terms of Service / ML Kit Terms** – siehe [NOTICE](NOTICE)
- AndroidX Health Connect (`connect-client`): **Apache License 2.0** – siehe [NOTICE](NOTICE)
- Windows-Paket: FlatLaf und kotlinx.serialization (**Apache 2.0**), Eclipse Temurin 17 JRE (**GPLv2 mit Classpath Exception**), Launch4j (**BSD 3-Clause**) – Hinweise im ZIP unter `THIRD-PARTY-NOTICES.txt` und `runtime/legal/`
