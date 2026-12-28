# Datenschutzerklärung / Privacy Policy

**Gültig ab / Effective: 28. Dezember 2026 / 28 December 2026**

ZeitPlaner ist eine lokale Zeit- und Selbstmanagement-App. Verantwortlich für das Projekt ist der Maintainer des öffentlichen Repositorys [chaotiKKK/ZeitPlaner](https://github.com/chaotiKKK/ZeitPlaner) (Kontakt über [GitHub Issues](https://github.com/chaotiKKK/ZeitPlaner/issues)). Es gibt kein Unternehmen, kein Benutzerkonto, keine Cloud und keine Analyse- oder Werbedienste.

## Deutsch

### Android-App (`de.zeitplaner.app`)

- **Keine Internetverbindung:** Die App besitzt keine `INTERNET`-Berechtigung. Sie überträgt keine Daten an den Entwickler oder an Dritte. Es gibt keine Konten, keine Telemetrie, keine Werbung und kein Tracking.
- **Lokale Speicherung:** Aufgaben, Schritte, Abhängigkeiten, Routinen, Check-ins, Pläne, Dokumente, OCR-Texte, Glukosewerte und Einstellungen werden ausschließlich lokal auf dem Gerät gespeichert (Room-Datenbank und DataStore). Gescannte Dokumentbilder liegen im privaten App-Speicher unter `filesDir/scans/`.
- **Amtspost & Kontoauszüge:** Antragsteller-Profil, Übergabenachweis und Einstellungen liegen in den lokalen SharedPreferences (`behoerdenpost`), importierte Kontoauszüge und erzeugte Pakete unter `filesDir/behoerdenpost/`. Dateien werden nur aus vom Nutzer ausgewählten Dateien oder einem per System-Dateiauswahl freigegebenen Ordner gelesen; die App fragt keine Bank-Zugangsdaten ab und greift nicht direkt auf Bankkonten zu. Es gibt keinen automatischen Upload und keinen automatischen Versand: Offizielle Behörden-Portale (z. B. der Digitale Briefkasten Wiesbaden) werden nur im externen Browser geöffnet; Teilen erfolgt ausschließlich über die System-Teilen-Auswahl durch den Nutzer. Alle Amtspost-Daten sind aus den Backup- und Geräteübertragungsregeln ausgeschlossen (`zeitplaner_behoerdenpost` in SharedPreferences sowie Kontoauszüge und Pakete unter `filesDir/behoerdenpost/`). Einzelne Kontoauszüge lassen sich in der App löschen; erzeugte Pakete und Übergabenachweis bleiben lokal, bis die App-Daten gelöscht werden.
- **Health Connect:** ZeitPlaner liest Blutzuckerwerte (`BloodGlucoseRecord`) nur nach ausdrücklicher Freigabe durch den Nutzer und ausschließlich lesend. Die Werte werden lokal in der App gespeichert und niemals an den Entwickler, an Google oder an andere Dritte übertragen. ZeitPlaner schreibt nie in Health Connect und greift nicht per Bluetooth oder NFC auf Sensoren zu. Die Berechtigung kann jederzeit in den Android-Einstellungen bzw. in Health Connect widerrufen werden.
- **Weitere optionale Berechtigungen:** Benachrichtigungen, exakte Alarme, Vollbild-Erinnerungen, Overlay, Standort (nur für Geofence-Erinnerungen), Kamera (nur über die Systemkamera bzw. den Google-Play-Dienste-Dokumentenscanner) und Spracheingabe (Systemdienst) werden nur für die jeweilige Funktion verwendet. Der Zugriff auf den Standort bleibt lokal; es werden keine Standortdaten übertragen.
- **Backups und Exporte:** Android Auto-Backup bzw. Geräteübertragung können die lokale Datenbank und Einstellungen sichern, sofern der Nutzer dies systemweit aktiviert. CSV-Exporte und Sicherungen werden nur auf ausdrückliche Aktion des Nutzers über die System-Dateiauswahl gespeichert.
- **Löschen:** Beim Deinstallieren der App oder beim Löschen der App-Daten werden die lokalen Daten entfernt. In Health Connect gespeicherte Werte werden dabei nicht gelöscht; sie können dort separat verwaltet werden.

### Windows-App (portables Paket)

- **Lokale Speicherung:** Alle Daten liegen in `%APPDATA%\ZeitPlaner\zeitplaner.json` (oder in dem mit `--data-dir` gewählten Ordner). Sicherungen werden nur auf ausdrückliche Aktion exportiert.
- **Amtspost & Kontoauszüge:** Profil, Einstellungen und Übergabenachweis stehen in `zeitplaner.json`; importierte Kontoauszüge und erzeugte Pakete liegen unter `<Datenordner>/behoerdenpost/`. Die App fragt keine Bank-Zugangsdaten ab, importiert nur lokal ausgewählte Dateien bzw. einen gewählten Ordner und lädt nichts automatisch hoch. Offizielle Behörden-Portale werden im Standardbrowser geöffnet; dort gelten die Datenschutzbestimmungen des jeweiligen Anbieters.
- **Update-Prüfung:** Wenn die Option „Automatisch nach Updates suchen“ aktiviert ist (Standard), ruft die App höchstens einmal täglich die öffentliche GitHub-API `https://api.github.com/repos/chaotiKKK/ZeitPlaner/releases/latest` ab. Wenn der Nutzer ein Update installiert, wird das Update-Paket von `https://github.com/chaotiKKK/ZeitPlaner/releases/...` geladen und mit SHA-256 geprüft. Dabei werden nur die üblichen Verbindungsdaten (z. B. IP-Adresse, Zeitpunkt, User-Agent `ZeitPlaner/<Version>`) an GitHub übertragen; GitHub verarbeitet sie nach seiner eigenen Datenschutzerklärung. Es werden keine ZeitPlaner-Daten, keine Kennungen und keine Gesundheitsdaten gesendet. Die automatische Prüfung lässt sich in den Einstellungen abschalten; die Prüfung kann auch manuell ausgelöst werden.
- **Keine weiteren Netzverbindungen:** Die Windows-App hat keine Konten, keine Cloud, keine Telemetrie, keine Werbung und keine Analysefunktionen.

### Dritte und Änderungen

- Die Verteilung über Google Play erfolgt durch Google; dabei gelten die Datenschutzbestimmungen von Google für den Play Store. Die App selbst sendet keine Daten an Google.
- Der Entwickler verkauft keine personenbezogenen Daten und gibt keine an Dritte weiter. Die einzige direkte Verbindung der Windows-App zu einem Dritten ist die oben beschriebene GitHub-Abfrage; dabei können Verbindungsdaten an GitHub übertragen werden. Der Entwickler selbst überträgt keine Daten in Drittländer.
- Diese Erklärung kann bei Änderungen der App angepasst werden; die aktuelle Fassung steht stets in diesem Repository.

## English

### Android app (`de.zeitplaner.app`)

- **No internet connection:** The app has no `INTERNET` permission. It sends no data to the developer or to third parties. There are no accounts, telemetry, advertising, or tracking.
- **Local storage:** Tasks, steps, dependencies, routines, check-ins, plans, documents, OCR text, glucose readings, and settings are stored only on the device (Room database and DataStore). Scanned document images are kept in private app storage under `filesDir/scans/`.
- **Authority mail & bank statements:** The applicant profile, handover record, and settings are stored in local SharedPreferences (`behoerdenpost`); imported bank statements and generated packages are stored under `filesDir/behoerdenpost/`. Files are read only from files selected by the user or a folder shared via the system folder picker; the app never asks for bank credentials and never accesses bank accounts directly. There is no automatic upload and no automatic sending: official authority portals (e.g. the Wiesbaden digital mailbox) are only opened in the external browser, and sharing happens only via the system share sheet on user action. All authority mail data is excluded from backup and device transfer rules (`zeitplaner_behoerdenpost` in SharedPreferences, plus bank statements and packages under `filesDir/behoerdenpost/`). Individual bank statements can be deleted in the app; generated packages and the handover record remain local until app data is cleared.
- **Health Connect:** ZeitPlaner reads blood glucose records (`BloodGlucoseRecord`) only after the user grants explicit permission and only in read-only mode. The values are stored locally in the app and are never sent to the developer, Google, or other third parties. ZeitPlaner never writes to Health Connect and does not access sensors via Bluetooth or NFC. Permission can be revoked at any time in Android settings or in Health Connect.
- **Other optional permissions:** Notifications, exact alarms, full-screen reminders, overlay, location (only for geofence reminders), camera (only via the system camera or the Google Play services document scanner), and speech recognition (system service) are used only for the selected feature. Location stays local; no location data is transmitted.
- **Backups and exports:** Android auto backup or device transfer may back up the local database and settings if the user enables this system-wide. CSV exports and backups are saved only when the user explicitly chooses so via the system file picker.
- **Deletion:** Uninstalling the app or clearing app data removes local data. Values stored in Health Connect are not deleted by uninstalling ZeitPlaner; they can be managed separately there.

### Windows app (portable package)

- **Local storage:** All data is stored in `%APPDATA%\ZeitPlaner\zeitplaner.json` (or the folder selected with `--data-dir`). Backups are exported only on explicit user action.
- **Authority mail & bank statements:** Profile, settings, and handover record are stored in `zeitplaner.json`; imported bank statements and generated packages are stored under `<data folder>/behoerdenpost/`. The app never asks for bank credentials, imports only locally selected files or a selected folder, and never uploads anything automatically. Official authority portals are opened in the default browser; their providers' privacy policies apply there.
- **Update check:** If “Check for updates automatically” is enabled (default), the app queries the public GitHub API `https://api.github.com/repos/chaotiKKK/ZeitPlaner/releases/latest` at most once a day. When the user installs an update, the update package is downloaded from `https://github.com/chaotiKKK/ZeitPlaner/releases/...` and verified with SHA-256. Only standard connection data (for example IP address, time, User-Agent `ZeitPlaner/<version>`) is sent to GitHub; GitHub processes it under its own privacy policy. No ZeitPlaner data, identifiers, or health data are sent. Automatic checks can be disabled in Settings; checks can also be started manually.
- **No other network connections:** The Windows app has no accounts, cloud, telemetry, advertising, or analytics.

### Third parties and changes

- Distribution via Google Play is provided by Google; Google's Play Store privacy terms apply to the store. The app itself sends no data to Google.
- The developer does not sell or share personal data with third parties. The only direct connection from the Windows app to a third party is the GitHub request described above; connection data may be sent to GitHub in that case. The developer itself does not transfer data to other countries.
- This policy may be updated when the app changes; the current version is always in this repository.
