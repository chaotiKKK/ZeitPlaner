# ZeitPlaner

[Deutsch](README.md) | **English**

**ZeitPlaner** is a comprehensive time and self-management app for Android built around calendar weeks (CW 1–53): a "Today" overview, a year planner, a realism check for planned periods, voice input for tasks and periods, escalating reminders, user-defined task steps to fight procrastination, user-defined daily routines with a rhythm overview and optional reminders, a mail scanner with local OCR text recognition and document management, and a local diabetes module with a glucose diary, Health Connect import, evaluation, and threshold alarms. In addition, there is a portable Windows version (desktop app on Kotlin/JVM with Swing/FlatLaf) that provides the platform-independent domain layer and local features for Windows 10/11 x64.

| Field | Value |
|---|---|
| App name | ZeitPlaner |
| Package | `de.zeitplaner.app` |
| Version | 1.5.0 (versionCode 7) |
| Min SDK | 26 (Android 8.0) |
| Target SDK | 34 (Android 14) |
| UI languages | German (primary), English (fallback when the system language is English) |
| Licenses | MIT (code), CC BY 4.0 (icons), Apache 2.0 (Material Icons / libraries), Google APIs Terms (ML Kit) |
| APK | `dist/ZeitPlaner-v1.5.0-release.apk` |
| Windows app | `dist/ZeitPlaner-v1.5.0-windows-x64.zip` (portable, Windows 10/11 x64, no installer) |
| Repository | [github.com/chaotiKKK/ZeitPlaner](https://github.com/chaotiKKK/ZeitPlaner) |
| Download | [Latest release (APK & Windows)](https://github.com/chaotiKKK/ZeitPlaner/releases/latest) |

> **Note:** Release `v1.5.0` includes the release APK `dist/ZeitPlaner-v1.5.0-release.apk` (Android 1.5.0, versionCode 7, 191 Android tests) and the portable Windows package `dist/ZeitPlaner-v1.5.0-windows-x64.zip` with task steps, task dependencies, and dark mode (209 tests in the desktop module: 191 shared domain tests + 18 store tests).

---

## Features

- **Categories** (color-coded, extensible): seven default categories with icon, color, weekly hours, and default duration, plus custom categories (name, emoji icon, color `#RRGGBB`, weekly hours 0–168, default duration 5–600 min).
  - 🏠 Tidying up `#7FD1C1` · 4 h/week · default 30 min
  - 🍽️ Doing dishes `#A8E6C1` · 3 h/week · default 20 min
  - 🧺 Laundry `#B8E0F2` · 3 h/week · default 45 min
  - 📦 Sorting & decluttering `#F2D8A8` · 2 h/week · default 60 min
  - 📄 Paperwork `#D9C8F2` · 2 h/week · default 30 min
  - 👶 Child `#F2C8D9` · 20 h/week · default 120 min
  - 🎉 Leisure `#C8F2DC` · 10 h/week · default 60 min
  - Total default weekly hours: 44 h. Default categories can be edited but not deleted; custom categories can only be deleted when no task is assigned to them.
- **Task model**: name, category, description, effort 5–600 min, recurrence (once / daily / weekly / every N weeks / monthly / quarterly / yearly), priority (low / medium / high / critical), constraints (weekdays only, weekend only, specific CW list, time-of-day window), maximum escalation level 0–5 (default 3), quiet hours (global / custom / off), reminder channels (notification, TTS, vibration, full screen, geofence, overlay), dependencies ("B only after A", including cycle detection), tags, start date.
- **Step by step against procrastination**: up to 30 user-defined substeps per task (title, duration 5–600 min), sortable and deletable. The task list shows progress, the next open step, and a "Done" button; each click checks off the next step. The last step completes the task automatically. For recurring tasks, the steps reset for the next occurrence; the same happens when a one-time task is reopened. The normal completed checkbox stays available.
- **Daily life & rhythm** (tab "Daily", German "Alltag"): user-defined routines with name, weekdays (Mon–Sun), start time, duration (5–600 min), optional category, and note. Day view with a week bar (7 days, previous/next week, jump to today), check-off for today and past days (future days locked), daily progress, streak (consecutive scheduled days), and weekly statistics.
  - **Optional routine reminders** (default: off; existing routines stay unchanged): can be enabled per routine with a lead time of 0/5/10/15/30/60/120/240 min, channels: notification (always the base) plus optional voice announcement, vibration, full screen, and overlay (geofence is excluded for routines), and a maximum escalation level 0–5 (default 3, prefilled from settings). The reminder time is the start time on the scheduled day minus the lead time; it may cross midnight into the previous day. Global quiet hours also apply to routines (shifted to the end of quiet hours without raising the level); there are no routine-specific quiet hours. Notifications, full screen, and overlay use the existing reminder channels; "Done" adds a check-in for the routine day and schedules the next reminder; "Later" escalates with the same snooze table as tasks. A tap on the notification opens the "Daily" tab (German "Alltag"). Routines without an enabled reminder stay check-in only.
- **Mail & documents** (button "Mail", German "Post", at the top of the task screen): camera scan with ML Kit Document Scanner on the device (automatic edge detection, perspective correction, rotation, filters; up to 20 pages, gallery import allowed) and a system camera fallback for single photos if Google Play services or the scanner module are missing. Pages are copied as high-resolution JPEGs into private app storage; local OCR (ML Kit Text Recognition, bundled Latin model) suggests a title and provides editable, searchable text. Management with title, type (letter/invoice/official/contract/notice/other), status (new/to do/waiting/done/archived), sender, recipient, document date, due date, reference number, tags, and notes; search over metadata and OCR text, status filter, due-date filter (all / due / overdue with counts; done and archived documents never count as due), add/remove/reorder pages, full-screen viewer with pinch zoom, and deletion including image files.
- **Diabetes & glucose** ("Glucose & alarms" card in the "Daily" tab (German "Alltag"), separate diabetes screen with a back arrow): local glucose diary with manual entry (mg/dL or mmol/L, optional note), Health Connect import (read-only; Android 9+, built into the system on Android 14+, with the Health Connect app on older devices), CSV import/export via the system file picker, and deletion of single entries or all entries. The screen shows the latest value with status and source, trend (↑↑/↗/→/↘/↓↓), 24-hour curve with target band and critical lines, evaluation for 7/14/30 days (time in range, below/above target, average, min–max, GMI estimate from 12 readings), and the list of recent values (load more in steps of 30, individually deletable).
  - **Health Connect**: reads only `BloodGlucoseRecord` (blood glucose), never writes to Health Connect, and does not access sensors via Bluetooth. It requires a sensor/glucose app that stores values in Health Connect. First sync: last 29 days (safety margin from the 30-day limit); afterwards incremental with 6 h overlap and deduplication by Health Connect record ID. Optional background read access for automatic syncs (WorkManager, at the earliest about every 15 minutes; the system may delay runs). While ZeitPlaner is open, the app syncs automatically: when the app starts or returns to the foreground, when the diabetes screen opens or resumes, and every 60 seconds while it is visible (at most once every 30 seconds); manual “Sync now” always works.
  - **Alarms**: configurable thresholds (default: critical low < 54, low < 70, target 70–180, high > 180, critical high > 250 mg/dL), unit mg/dL or mmol/L, alarms on/off (default: off), repeat 5–240 min (default 15). High-priority notification with alarm sound/vibration and an "Acknowledge" action; only fresh values (≤ 30 min) trigger an alarm, 5 mg/dL hysteresis prevents flapping, and an escalation (low → critical low or high → critical high) alarms immediately.
  - **Safety**: not a medical device, not an approved CGM alarm system, no dosing recommendations. Alarms depend on available, synchronized data and may be delayed or not fire at all. A disclaimer is shown on the diabetes screen, in the Health Connect privacy statement, and in alarm texts.
- **Today overview** (Planner tab, top card): day dashboard across all modules with three tappable tiles – due/overdue tasks, completed/open daily routines, and due/overdue mail. Below that, up to three tasks in focus with direct check-off (a one-time task is closed; a recurring task schedules the next date) or tap on the text for the task editor, up to three open routines with direct check-off for today, and a hint about further entries. Overdue mail and tasks are highlighted in red; all actions use the existing local repositories. The card has its own ViewModel state with a minute ticker: routine check-ins and document changes no longer recalculate the year planner, and a day change becomes visible within one minute at the latest.
- **Task list**: filters "All / Open / Today / Overdue / Done" with counts; overdue open tasks (reminder time before today's start of day) carry a red "Overdue" chip. In the task editor, an existing task can be duplicated via the copy icon: the copy takes over the task's fields as a new, unsaved task with the name "… (Copy)", resets substeps, does not put a past reminder date into the past, and reactivates the reminder for a completed task. The copy is created only when "Save" is pressed.
- **Year planner**: CW 1–53 in four quarter cards, saved plans colored in the week cells (traffic-light color), plan selection with details and deletion, highlighting of the last saved plan.
- **Plan – Mode A "Specify period → realism check"**: period as quarter, month, or arbitrary week span (also by voice); tasks single, multiple, or all; utilization overall and per category with progress bars; traffic-light rating; for red, a concrete suggestion with extra time, tasks to move, extension, and splitting.
- **Plan – Mode B "Specify tasks → calculate period"**: start year and start CW (also by voice); calculation of the earliest realistic period including recurrences and constraints; graphical highlight in the year planner after saving.
- **Voice input**: system speech recognition (`RecognizerIntent`, `de-DE`) with a deterministic German text parser for evaluation and as a fallback dialog when speech recognition is unavailable. Works offline for tasks, periods, start CW, and daily routines. For routines, the parser handles name, days (daily, weekdays, weekend, or individual weekdays), start time ("um 7", "7 Uhr", "7:30"), duration, category, reminder on/off, lead time (minutes, "halbe/viertel Stunde", hours up to 240 min), channels (vibration, voice announcement, full screen, overlay; "ohne Vibration"), and maximum escalation level 0–5. The microphone in the daily header opens the prefilled routine editor.
- **Escalating reminders**: reminder time per task and optionally per daily routine, channels opt-in, levels 0–5, "Later" shortens the interval and raises the level up to the configured maximum; notification actions "Done"/"Later"; full-screen activity from level 3; overlay card from level 4 – for both tasks and routines.
- **Reliability**: AlarmManager (exact alarms, inexact fallback), WorkManager watchdog every 15 min for due task and routine reminders (also re-sets future waiting task alarms), restoration after reboot/update/time change and on app start for both reminder types (`RescheduleWorker`; already visible notifications are not repeated), geofence re-registration, retry logic for missed reminders.
- **Settings**: global quiet hours, TTS master switch, default escalation level, category management, permission status with direct actions, formula dialog, about section.
- **Design**: teal (`#00695C` / pastel `#B9F3EA`) + pastel green (`#C8F2DC`), high contrast, large readable typography, light and dark mode, Material 3.
- **Privacy**: all data stays local (Room + DataStore, scan images under `filesDir/scans/`); **no `INTERNET` permission** (removed via manifest merger), no account, no cloud, no analytics. Health Connect values are only read and stored locally in the database; nothing is ever written to Health Connect. Scan images are not included in Android backup rules; the database with metadata/OCR text/glucose values, routines, check-ins, and reminder fields, as well as the DataStore settings (including `zeitplaner_diabetes`), can be backed up via Android auto backup or device transfer if the user enables it system-wide. There is no own cloud and no in-app upload function.

---

## Project structure

```
app/src/main/java/de/zeitplaner/app/
  core/AppCoordinator.kt          In-process navigation/highlight/voice draft
  data/local/                     Room: entities, DAOs, converters, mappers, seed callback
  data/repository/                SettingsRepository, TaskRepository, PlanRepository, RoutineRepository, DocumentRepository,
                                  DiabetesRepository, DiabetesSettingsRepository
  data/healthconnect/             HealthConnectDataSource (status, permissions, paginated reading of BloodGlucoseRecord)
  di/AppModule.kt                 Hilt providers (Room incl. MIGRATION_1_2 + MIGRATION_2_3 + MIGRATION_3_4, DAOs)
  domain/model/Models.kt          RecurrenceType, Priority, QuietHoursMode, PlanMode, ReminderChannels, DocumentType, DocumentStatus, CategorySpec, TaskSpec, DefaultCategories
  domain/diabetes/                GlucoseModels, GlucoseCalculator (conversion, statistics, trend), GlucoseAlarmEvaluator, GlucoseCsv, HealthConnectSyncPolicy
  domain/documents/               DocumentUtils (title suggestion, tags, OCR text merging), DocumentDueRules (open/due/overdue)
  domain/rhythm/RhythmCalculator.kt  Day mask, streak, weekly statistics
  domain/rhythm/RoutineReminderCalculator.kt  Lead time, reminder time, next reminder, grace period
  domain/tasks/TaskRules.kt       One-time done, due today, overdue, copy name
  domain/today/TodayOverviewCalculator.kt  Today overview for tasks, routines, and mail
  domain/planner/                 Period.kt (ISO weeks, months, quarters, WeekListParser), RecurrenceCalculator, PlanningEngine
  domain/reminder/                QuietHours, EscalationPolicy, DependencyRules
  domain/voice/VoiceParser.kt     German task/period/routine parser
  reminders/                      ReminderScheduler, ReminderDelivery, ReminderReceiver, GeofenceManager/Receiver,
                                  RoutineReminderScheduler, RoutineReminderReceiver, RoutineReminderDelivery,
                                  ReminderOverlayService, ReminderFullScreenActivity, Workers (incl. DiabetesSyncWorker), ReminderTts,
                                  DiabetesAlarmNotifier, DiabetesAlarmReceiver
  ui/                             MainActivity, App (navigation + 5 bottom tabs), AppViewModel, Theme, components
  ui/planner|tasks|plan|settings|rhythm  Screens + ViewModels (incl. TodayCard with its own TodayViewModel in the planner, overdue filter and duplication in the task area)
  ui/documents/                   DocumentScanner.kt (ML Kit + system camera fallback), DocumentImages.kt, screens + ViewModels
  ui/diabetes/                    DiabetesScreen, DiabetesViewModel, DiabetesDialogs, GlucoseChart, DiabetesUiHelpers,
                                  HealthConnectRationaleActivity (privacy/purpose page for Health Connect)
  ui/voice/VoiceInputButton.kt    Speech recognition + fallback dialog
app/src/test/java/...             191 JUnit 4 unit tests
scripts/build-release-apk.sh      Keystore generation, tests, release build, apksigner check incl. signer DN check
desktop/src/main/kotlin/de/zeitplaner/desktop/
  Main.kt, ui/MainFrame.kt        Entry point (--version, --selfcheck, --data-dir), window with 7 tabs, notification area, reminder/alarm dialogs
  model/DesktopModels.kt          @Serializable models + mappers to the shared domain layer
  data/DesktopStore.kt            Local JSON store, backup, CSV, task/routine/mail/glucose/plan logic
  ui/                             Ui.kt, AppIcon.kt, TodayPanel, TasksPanel, PlannerPanel, RoutinesPanel, DiabetesPanel, DocumentsPanel, SettingsPanel
desktop/src/test/kotlin/de/zeitplaner/desktop/data/DesktopStoreTest.kt  18 store tests (desktop module)
desktop/build.gradle.kts          Kotlin/JVM module; includes app/.../domain and its tests
scripts/build-windows.sh          Tests, fat JAR, Temurin 17 JRE, Launch4j EXE, icon, and ZIP to dist/
```

Stack: Kotlin 2.0.20, Jetpack Compose (BOM 2024.09.03), Material 3, Navigation Compose 2.8.0, Room 2.6.1 (KSP), DataStore Preferences 1.1.1, WorkManager 2.9.1, Hilt 2.52, Play Services Location 21.3.0, ML Kit Document Scanner 16.0.0 (Google Play services), ML Kit Text Recognition 16.0.1 (bundled Latin model), kotlinx-coroutines-play-services 1.9.0, AndroidX Health Connect `connect-client` 1.1.0-alpha08, AGP 8.5.2, Gradle 8.7, JDK 17. Note on the Health Connect version: `1.1.0-alpha08` is pinned on purpose because it contains `BloodGlucoseRecord` including the `BloodGlucose` unit and compiles with `compileSdk 34` / AGP 8.5.2; stable `1.1.0` requires `compileSdk 36` and AGP ≥ 8.9.1.

Desktop module (`:desktop`): Kotlin/JVM 17, Swing + FlatLaf 3.5.4, kotlinx.serialization-json 1.7.3, JUnit 4.13.2; it includes the pure Kotlin domain layer from `app/src/main/java/de/zeitplaner/app/domain` and its tests unchanged.

---

## Build & sign

Prerequisites: JDK 17, Android SDK with platform 34 and build-tools 34.0.0. Set `ANDROID_HOME` or create `local.properties` with `sdk.dir=...`.

```bash
export JAVA_HOME=/path/to/jdk-17
export ANDROID_HOME=/path/to/android-sdk

# Unit tests
./gradlew testDebugUnitTest

# Debug APK
./gradlew assembleDebug

# Signed release APK incl. tests, keystore generation, and signature check
./scripts/build-release-apk.sh
# optional, e.g. --no-daemon when RAM is low
```

Result: `dist/ZeitPlaner-v1.5.0-release.apk` (copy from `app/build/outputs/apk/release/`).

**Signing:** On the first run, the script creates a local 4096-bit RSA keystore under `keystore/zeitplaner-release.jks` and writes the credentials to the git-ignored file `keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`). Both files are required for future updates of the same app and must not be lost or published. Alternatively, you can create `keystore.properties` yourself in advance; `app/build.gradle.kts` reads it. Without `keystore.properties`, Gradle falls back to debug signing for local builds; the release script does not accept such a debug signature (see below). R8 (minify + resource shrinking) is enabled for release.

---

## Windows version (desktop)

In addition to the Android app there is a portable Windows package for Windows 10/11 (x64). It needs no installer and no Java on the PC: the ZIP contains `ZeitPlaner.exe`, the fat JAR (`app/ZeitPlaner.jar`), a bundled Eclipse Temurin 17 JRE (`runtime/`), and `ZeitPlaner.bat` as a start fallback. The EXE is not code-signed (SmartScreen warning possible); the package needs no admin rights.

**Build:**

```bash
export JAVA_HOME=/path/to/jdk-17
./scripts/build-windows.sh
```

Prerequisites: bash, JDK 17, `curl`, `unzip`, `zip`, `tar`, `python3`. The script downloads Launch4j 3.50 and the Temurin 17 JRE once into `desktop/build/windows-cache/` (usable offline afterwards), runs `:desktop:test` and `:desktop:fatJar`, creates the icon, builds `ZeitPlaner.exe`, checks the PE header and embedded JAR, writes `LIESMICH.txt` and `THIRD-PARTY-NOTICES.txt`, and creates `dist/ZeitPlaner-v1.5.0-windows-x64.zip` (about 49 MB, 387 files). Existing Android APKs in `dist/` are not touched.

**Start and data:**

- Start `ZeitPlaner.exe` (or `ZeitPlaner.bat` if SmartScreen/antivirus blocks the EXE).
- All data stays local in `%APPDATA%\ZeitPlaner\zeitplaner.json` (no internet, no account, no cloud). Different folder: `ZeitPlaner.exe --data-dir=path`.
- The Windows app uses its own data store; the Android database is not imported. Glucose readings can be exchanged via CSV.
- Closing the window hides the app to the notification area (system tray); exit via the tray icon or `File → Exit`.
- Start options: `--data-dir=path` and `--english` / `--german` also work with `ZeitPlaner.exe`. Run `--version` and `--selfcheck` (headless smoke test of store and domain logic) from a console: `runtime\bin\java.exe -jar app\ZeitPlaner.jar --selfcheck` (the GUI EXE prints no console output).

**Included features:** Today overview; tasks (one-time/recurring, filters, search, duplicate, complete, reminders, task steps with progress and “Complete step”, task dependencies with cycle check and reminder gating); planner (year planner with saved plans, Mode A and Mode B); routines (week bar, check-off for today/past days, streak, weekly balance); diabetes (manual entry, CSV import/export with dedupe, 24-hour curve, 7/14/30-day evaluation, threshold alarms); mail/documents (search, status/due filters, notes, tags, optional local file link); settings (categories, appearance with light/dark mode, global quiet hours, data folder, JSON backup import/export).

**Deliberate limits of the Windows version:**

- Reminders and glucose alarms are shown only while the app is running or remains in the notification area; there is no Windows autostart service and no scheduled work outside the running app.
- Health Connect, camera scan/OCR, location geofence, voice control, full-screen/overlay reminders, and voice output (TTS) are not ported; routines have no reminders, only check-ins.
- Not a medical device and not an approved CGM alarm system; no dosing recommendations. Alarms can be delayed or not fire at all.

**Checked:** `./gradlew :desktop:test` (209 tests green: 191 shared domain tests + 18 store tests), `./gradlew :desktop:fatJar`, headless self-test `java -jar ... --selfcheck` (all items ok), PE header of `ZeitPlaner.exe`, embedded JAR (MainKt, FlatLaf, kotlinx.serialization), ZIP integrity (`unzip -t`). **Not checked:** The Swing UI was not started in this environment (no display), and `ZeitPlaner.exe` was not run under Windows (no Windows/Wine). The first real start, layout, dark-mode switch, task steps/dependencies, tray behavior, reminder/alarm dialogs, CSV file dialogs, and the EXE under Windows (including the SmartScreen warning) must be checked on a Windows machine.

## Backup & signing rules

- **Backup rules:** `backup_rules.xml` (Android 8–11) and `data_extraction_rules.xml` (Android 12+) include only: the Room database `database/` (all tables including `routines` with the new reminder fields, `routine_checkins`, tasks, steps, documents, glucose), the DataStore folder `file/datastore/` (settings including `zeitplaner_settings` and `zeitplaner_diabetes`), and `sharedpref/`. Not included are mail scan images under `filesDir/scans/`, cache, and temporary files. The rules apply to cloud backup and device transfer, but only if the user enables Android backup system-wide; the app has no own cloud and no upload function. Android alarms and WorkManager states are not backed up but rebuilt from the database on app start (`RescheduleWorker` after backup restore or force-stop), after reboot/update/time change (`RescheduleWorker`), or by the watchdog.
- **Signing rules:** Release builds are signed with the release keystore (certificate DN `CN=ZeitPlaner, OU=Mobile, O=ZeitPlaner, C=DE`, RSA 4096). `scripts/build-release-apk.sh` runs tests and the release build, checks the APK with `apksigner verify --print-certs`, and **aborts** if `apksigner` is missing, the debug key (`CN=Android Debug`) was used, or the signer DN does not match the expected release DN; in that case the faulty APK is not copied to `dist/`. Keystore (`keystore/`) and `keystore.properties` are excluded in `.gitignore` and must not be committed or shared. Release builds contain no `INTERNET` and no `CAMERA` permission (verified during the APK check).

---

## Database & migrations

Room database `zeitplaner.db`, **version 4** (schema exported under `app/schemas/de.zeitplaner.app.data.local.AppDatabase/4.json`). `MIGRATION_1_2`, `MIGRATION_2_3`, and `MIGRATION_3_4` extend existing databases without data loss:

| Table | Purpose | Keys / relations |
|---|---|---|
| `task_steps` | user-defined task steps | `taskId` → `tasks.id` (CASCADE), index `taskId` |
| `routines` | user-defined daily routines incl. optional reminder fields (`reminderEnabled`, `reminderLeadMinutes`, `channels`, `maxEscalation`, `reminderAt`, `reminderDay`, `isReminderActive`, `escalationLevel`) | `categoryId` → `categories.id` (SET NULL), index `categoryId` |
| `routine_checkins` | check-offs per routine and day | PK `(routineId, epochDay)`, `routineId` → `routines.id` (CASCADE), index `epochDay` |
| `documents` | document metadata, status, tags, OCR text | – |
| `document_pages` | page order and image file names | `documentId` → `documents.id` (CASCADE), index `documentId` |
| `glucose_readings` | local glucose diary (value, timestamp, source, external ID, note) – new in version 3 | index `timestamp`, unique index `externalId` (NULL allowed for manual entries) |

`MIGRATION_3_4` adds eight columns to `routines` via `ALTER TABLE` with defaults `reminderEnabled=0`, `reminderLeadMinutes=0`, `channels=1` (notification), `maxEscalation=3`, `isReminderActive=0`, `escalationLevel=0`, and the nullable columns `reminderAt` and `reminderDay`. Existing routines therefore remain without reminders and keep their check-ins; the SQL statements were matched against the exported schemas 3 and 4 (columns, affinities, `NOT NULL`, defaults, indexes, foreign keys incl. `ON DELETE`).

Scan images are stored as JPEG under `filesDir/scans/` (not in the database). The SQL statements of all three migrations were matched against the exported schemas 2, 3, and 4; an instrumented migration test on a device/emulator was not possible in this environment. Diabetes settings, last sync time, and alarm hysteresis state are stored in a separate DataStore (`zeitplaner_diabetes`).

---

## Calculation formula (documented & tested)

All calculation logic is pure Kotlin without Android dependencies in `domain/planner` and `domain/reminder` and is covered by unit tests. The same text is available in the app under **Settings → Calculation → Show calculation formula**.

### Calendar (ISO 8601)

- CW 1 is the week that contains January 4; weeks start on Monday. A year has 53 weeks if January 1 is a Thursday or a leap year starts on a Wednesday (2026: 53 weeks).
- Year = CW 1–52/53. Quarter: Q1 = CW 1–13, Q2 = 14–26, Q3 = 27–39, Q4 = 40–end of year (52 or 53).
- Month = all weeks whose Thursday falls in the month (4 or 5 weeks; e.g. March 2026 = CW 10–13, December 2026 = CW 49–53).
- CW constraints are lists of CW numbers 1–53 (`10, 12–14`, `kw 5 bis 7`). For recurrences, the CW number is compared across years (CW 1 in 2026 and 2027 is "CW 1").

### Occurrences in the period (recurrences)

- **Once (ONCE)**: always counts as **1** occurrence in the period; if the optionally allowed CW is outside, the effort is still planned and the hint `AllowedWeeksOutside` is shown. Completed one-time tasks are ignored (not planned, not selectable).
- **Daily (DAILY)**: every day from the start date (anchor), filtered by "weekdays only" / "weekend only" and allowed CW.
- **Weekly / every N weeks**: anchor + 7 days / + 7·N days, then shifted to the next allowed day (Mon–Fri or Sat/Sun, at most 6 days forward). CW filter and period boundaries apply to the shifted date.
- **Monthly / quarterly / yearly**: same day of the month as the anchor, capped at the end of the month (e.g. 31 Jan → 28 Feb), every 1 / 3 / 12 months, then shifted to the next allowed day. For yearly on 29 Feb, 28 Feb is used in non-leap years.
- **Next occurrence** (`nextOccurrenceAfter`) is the first occurrence strictly after today's date; "Done" on recurrences schedules the reminder for that date at the same time.

### Mode A – specify period → realism check

For each used category *k* and the period with *W* weeks:

```
Demand(k)      = Σ over tasks a in k:  estimated minutes(a) × occurrences(a, period)
Capacity(k)    = weekly hours(k) × 60 × W
Utilization(k) = Demand(k) ÷ Capacity(k)              (capacity 0 and demand > 0 → infinite / red)
```

- **Overall utilization** = Σ demand of all selected tasks ÷ Σ capacity of all categories that contain selected tasks. (Only used categories are considered; unused categories do not dilute utilization.)
- **Traffic light** (exact integer math, no rounding errors):
  - 🟢 **Realistic**: utilization < 80 % (demand·5 < capacity·4)
  - 🟡 **Feasible, but tight**: 80 % ≤ utilization ≤ 100 %
  - 🔴 **Unrealistic**: utilization > 100 % (demand > capacity)
  - Demand 0 → green; capacity 0 with demand > 0 → red.
- **Overall light** = worst light among overall utilization and all category lights (order green < yellow < red). Thus an overloaded category turns the result red even when other categories have plenty of room.
- **Hints** (yellow box): no occurrence in the period (`NoOccurrence`), allowed CW of a one-time task outside the period (`AllowedWeeksOutside`), time-of-day window shorter than the estimated effort (`TimeWindowShorterThanTask`), category with 0 weekly hours (`ZeroCategoryCapacity`).

**Red suggestion** (only when overall light is red):

- **Additional demand** = Σ shortfalls `max(0, Demand(k) − Capacity(k))` of all overloaded categories, shown as "You need … more time".
- **Move tasks**: for each overloaded category, tasks with the largest demand (minutes in the period) are selected in descending order until their demand sum covers the shortfall.
- **Extend**: tests period length +1 to +52 weeks by a complete recalculation (incl. additional recurrences); the smallest number of additional weeks at which no category is above 100 % is suggested. If an overloaded category has 0 weekly hours or a category stays permanently overloaded due to recurring tasks, `extensionWeeks = null`; the text then says "increase weekly hours or reduce recurrence".
- **Split**: tasks from 120 minutes estimated effort, in descending duration, at most three candidates.

### Mode B – specify tasks → calculate period

- Input: selected open tasks, start CW (year + CW 1–52/53), and horizon (default 53 weeks).
- For length *L* = 1, 2, 3, … up to 53, the period `[Start, Start + (L−1) weeks]` (across year boundaries) is analyzed completely as in Mode A.
- A period is **realistically feasible** if:
  1. every used category satisfies `Demand(k) ≤ Capacity(k)` (utilization ≤ 100 %, i.e. green or yellow), **and**
  2. every one-time task with a CW constraint has at least one of its allowed CW numbers in the period.
- The **first** (shortest) period that meets both conditions is output; its utilization may be yellow (up to 100 %) or green. The analysis is shown in color in the result and in the year planner.
- If no period matches, the reason is reported as `ZERO_CAPACITY` (at least one category with 0 weekly hours), `WEEK_CONSTRAINTS` (CW constraints not met in the last checked period), and `NOT_ENOUGH_CAPACITY` (permanent overload, typically from recurring tasks whose weekly demand exceeds the weekly hours); in addition, utilization after the full horizon is shown.

### Reminders, escalation, quiet hours, dependencies

- **Channels** (bitmask): notification (base), TTS, vibration, full screen, geofence, overlay. If at least one channel is selected, the notification is always included (it carries the "Done" and "Later" actions); mask 0 = no reminder.
- **Escalation levels 0–5**, effective level = `min(level, maximum escalation level)`:
  - "Later" delay (minutes) after the current level: `0→10, 1→5, 2→3, 3→2, 4→1, 5→1`.
  - Each "Later" raises the level by 1 up to the task's maximum; with maximum level 0 the level stays 0.
  - Notification sound: level 0 = normal channel, from level 1 = high channel; from level 4 ongoing.
  - TTS: speaks only if the TTS channel is selected **and** the global TTS switch is on; text becomes more urgent per level.
  - Vibration: intensity `max(1, level)` with the vibration channel selected (level 0 → 1), 0 = off.
  - Full screen: from level 3, only with the full-screen channel and granted system permission (`canUseFullScreenIntent`, Android 14+).
  - Overlay: from level 4, only with the overlay channel and granted "Display over other apps" permission.
  - Geofence: additional trigger on **entering** the circle (radius 50–5000 m, no initial trigger on save); on entry the reminder becomes due immediately if not already active, then passes quiet-hours/dependency checks and escalation.
- **Quiet hours**: global (default 22:00–07:00), custom per task, or off. Across midnight allowed; start = end means no quiet hours. If a due reminder falls into quiet hours, it is moved to the end of quiet hours (without raising the level).
- **Dependencies**: a prerequisite is satisfied when it is a completed one-time task or a recurring task has been completed at least once (`lastCompletedAt != null`). Unmet dependencies shift the attempt by 15 minutes; when a prerequisite is completed, waiting dependent reminders are rescheduled immediately. Cycles (including self-reference) are rejected on save.

### Daily routine reminders

- **Category values (default):** seven categories with `(weekly hours, default duration)`: Tidying up (4 h, 30 min), Doing dishes (3 h, 20 min), Laundry (3 h, 45 min), Sorting & decluttering (2 h, 60 min), Paperwork (2 h, 30 min), Child (20 h, 120 min), Leisure (10 h, 60 min); total 44 h/week. All values are editable; default categories cannot be deleted.
- **Time:** `reminder time = scheduled routine day at start minute − lead time` in the local time zone. Lead time = 0/5/10/15/30/60/120/240 min; other numbers (especially from voice input) are rounded to the nearest supported value. A large lead time rolls into the previous day (e.g. 01:00 with 240 min → 21:00 of the previous day). On time zone changes, waiting, non-postponed reminders are recalculated from `reminderDay`, `startMinute`, and lead time in the new time zone (postponed "Later" appointments keep their absolute time).
- **Next reminder:** first scheduled day (search up to 370 days) whose reminder time is strictly after "now". After a check-in/"Done" for day D, the search starts strictly after D (`afterEpochDayExclusive = D`) so the same day does not fire again.
- **Grace period:** an alarm that arrives at most 5 s early is rescheduled to the exact time. If the time is exceeded by more than 4 h (e.g. the device was off), the reminder is skipped and the next appointment is scheduled.
- **Quiet hours:** only the global quiet hours from settings apply (no routine-specific override). If the delivery time falls into quiet hours, it is moved to their end; the escalation level stays unchanged.
- **Channels:** notification is always active (base for actions); optional voice announcement (only with the global TTS switch on), vibration, full screen (from level 3 and with system permission), and overlay (from level 4 and with permission). Geofence is removed for routines (`ReminderChannels.normalizeRoutine`). Notification IDs are `2,000,000,000 + routineId mod 1,000,000` and do not collide with task IDs (max 1,999,999,999) or glucose alarms (`2,100,000,001`).
- **Escalation:** same table as tasks: "Later" waits `[10, 5, 3, 2, 1, 1]` minutes depending on level 0–5 and raises the level by 1 up to `maxEscalation` (0–5, default 3); vibration intensity `max(1, level)`; full screen from level 3; overlay from level 4. "Later" schedules `now + delay` and sets `isReminderActive=false`; "Done" adds a check-in for `reminderDay`, cancels alarm and overlay, and schedules the next appointment. The global TTS and quiet-hours logic is shared.
- **Check-in reconciliation:** manual check-off is allowed only for today and past days. A check-in for `reminderDay` ends a running or waiting alarm and schedules the next day; unchecking schedules anew from now (level 0). If a reminder becomes due while a check-in already exists for its day, it is discarded and the next day is scheduled. "Done" only works for an active alarm (`isReminderActive=true`); duplicate or stale "Done" actions (e.g. after "Later" or a check-in) are no-ops and do not consume a later day. "Later" checks the same active state; the mutex-guarded state machine prevents double triggering, and an alarm is active only once and becomes due again only after "Later".
- **Trigger/restoration:** AlarmManager (exact, otherwise inexact) plus a 15-minute WorkManager watchdog (`fireDueRoutineReminders`) that triggers due waiting reminders and re-sets future waiting alarms. On app start (`RescheduleWorker`, e.g. after Android backup restore or force-stop), after reboot/update/time change (`RescheduleWorker`), active reminders are delivered again (with quiet-hours check; already visible notifications are not repeated), due waiting reminders are triggered or rolled forward, and future ones are scheduled anew. A tap on the notification opens the "Daily" tab (German "Alltag").

### Glucose, statistics & alarms

- **Conversion & storage**: all values are stored canonically in mg/dL. Display either in mg/dL (rounded to an integer) or mmol/L (1 decimal place, `mmol/L = mg/dL ÷ 18.0182`). Plausible range: 20–600 mg/dL (about 1.1–33.3 mmol/L); manual entries and CSV rows outside are rejected or skipped.
- **Classification** against the configurable thresholds (default `54 / 70 / 180 / 250 mg/dL`): `value < critical low` → critical low; `< target from` → low; `> target to` → high; `> critical high` → critical high; otherwise in target range (thresholds 70 and 180 are inclusive in the target range). Configurable ranges: critical low 35–100, target from 45–150, target to 120–350, critical high 180–450 mg/dL, strictly ascending; repeat 5–240 minutes.
- **Evaluation** (7/14/30-day window from now): time in target range = share of status "in target range"; below target = low + critical low; above target = high + critical high; average, minimum, maximum. **GMI** = `3.31 + 0.02392 × mean glucose (mg/dL)` in percent, only from 12 readings in the period, explicitly an estimate and not a laboratory HbA1c.
- **Trend**: rate = Δ mg/dL ÷ minutes between the two newest values, only when interval 0 < Δt ≤ 90 min; ≥ 2 rising fast (↑↑), ≥ 1 rising (↗), ≤ −1 falling (↘), ≤ −2 falling fast (↓↓), otherwise stable (→).
- **Alarm logic** (pure function `GlucoseAlarmEvaluator`): only fresh values with age ≤ 30 min (5 min future tolerance) trigger an alarm. An episode stays active until the value crosses back over the target threshold by 5 mg/dL (low: `≥ target from + 5`, high: `≤ target to − 5`) so values at the threshold do not flap. Within the same episode, an escalation (low → critical low or high → critical high) alarms immediately; otherwise it reminds again after `repeat` minutes. "Acknowledge" clears the notification and restarts the cooldown. Old values (e.g. historical CSV import or first Health Connect sync) do not trigger an alarm; alarms are off by default and are checked only after enabling them in settings. If the newest value is deleted, the alarm state is re-evaluated: a remaining fresh value alarms again with its value if applicable, otherwise state and notification are removed. The freshness display updates every 30 seconds while the screen is open.
- **Health Connect sync**: read-only, only `BloodGlucoseRecord`; first sync reads the last 29 days, afterwards from `max(now − 28 days, last sync − 6 hours)` to now (safety margin from the 30-day limit without history permission). Deduplication via `hc:<metadata.id>`; CSV deduplication via SHA-256 of timestamp, mg/dL, and note. The worker runs at the earliest every 15 minutes and only when automatic sync is enabled, read access is granted, and – if supported by the Health Connect version – background access is allowed. In the foreground, the app syncs automatically when automatic sync is enabled and read access is granted: when the app starts or returns to the foreground, when the diabetes screen opens or resumes, and every 60 seconds while it is visible. Automatic syncs run at most once every 30 seconds and are protected against parallel runs; manual “Sync now” always works independently. The rules live in `HealthConnectSyncPolicy` and are covered by unit tests. No data is written to Health Connect and no history permission (> 30 days) is requested.
- **CSV format**: export as UTF-8 with BOM, semicolon-separated: `Zeitpunkt;Glukose;Einheit;Notiz` (timestamp;glucose;unit;note; timestamp `yyyy-MM-dd HH:mm:ss` in local time, unit of the current display, mmol/L with 1 decimal place). Import accepts `;`, `,`, or tab, optionally with header, ISO or German date formats, separate date/time columns, and mg/dL or mmol/L from the unit column, value suffix, or header. Rows without a recognizable unit are deliberately skipped (no heuristics, to avoid conversion errors); maximum 2 MB. The separator is determined from the column consistency of several rows (on ties `;` before tab before `,`, so tab files with decimal commas are not treated as comma CSV). A header is recognized as the first line only if it contains neither a readable timestamp nor a numeric glucose value; notes such as "value" or "note" in a headerless file are therefore not mistaken for a header.

### Voice input (examples)

The speech parser understands German. The examples show the supported forms; the English explanation follows each command in parentheses.

- **Task:** "Wäsche waschen 45 Minuten morgen 18 Uhr Kategorie Wäsche Priorität hoch" (do laundry, 45 minutes, tomorrow 6 pm, category Laundry, priority high), "Aufräumen jeden Samstag 30 Minuten" (tidy up every Saturday, 30 minutes), "Steuerunterlagen alle 3 Wochen 2 Stunden nur werktags" (tax documents every 3 weeks, 2 hours, weekdays only), "Zimmer aufräumen täglich 20 Minuten zwischen 16 und 18 Uhr" (tidy the room daily, 20 minutes, between 4 and 6 pm), "Hecke schneiden KW 10 bis 14" (trim the hedge in CW 10 to 14), "Fenster putzen nur am Wochenende 60 Minuten" (clean windows, weekend only, 60 minutes), "Bericht schreiben #arbeit 90 Minuten" (write report #work, 90 minutes).
  - Numbers as digits or words ("eine Stunde", "halbe Stunde", "2,5 Stunden" – one hour, half an hour, 2.5 hours); duration limited to 5–600 min.
  - Date: heute / morgen / übermorgen (today / tomorrow / day after tomorrow), `TT.MM.(JJJJ)` (DD.MM.(YYYY)), "am 5. März" (on 5 March), "nächsten Montag" (next Monday), "in 3 Tagen" (in 3 days), "in 2 Wochen" (in 2 weeks).
  - Time: "18 Uhr" (6 pm), "18:30", "18 Uhr 30"; without a date today if the time is still ahead, otherwise tomorrow.
  - Category: explicitly "Kategorie X" (category X) or the first match of a category name in the text (the title is kept).
- **Daily routine:** "Zähne putzen täglich 7 Uhr 5 Minuten Erinnerung 10 Minuten vorher" (brush teeth daily at 7 am, 5 minutes, reminder 10 minutes before), "Wäsche waschen montags und donnerstags 8:30 Uhr 45 Minuten Kategorie Wäsche" (do laundry on Mondays and Thursdays at 8:30 am, 45 minutes, category Laundry), "Aufräumen werktags 17:30 Uhr 15 Minuten mit Sprachansage und Vollbild Eskalation 4" (tidy up on weekdays at 5:30 pm, 15 minutes, with voice announcement and full screen, escalation 4), "Müll rausbringen jeden Dienstag 18 Uhr ohne Erinnerung" (take out the bins every Tuesday at 6 pm without a reminder), "Meditieren täglich 20 Minuten mit Vibration Erinnerung halbe Stunde vorher" (meditate daily, 20 minutes, with vibration, reminder half an hour before), "Lesen jeden Tag 30 Minuten Erinnerung 2 Stunden vorher" (read every day, 30 minutes, reminder 2 hours before).
  - Days: "täglich"/"jeden Tag"/"alle Tage" (daily/every day), "werktags"/"montags bis freitags" (weekdays/Monday to Friday), "Wochenende"/"samstags und sonntags" (weekend/Saturdays and Sundays), or individual weekdays (also lists like "montags und donnerstags" – Mondays and Thursdays).
  - Start time: "um 7", "7 Uhr", "7 Uhr 30", "7:30 Uhr"; duration as for tasks (5–600 min).
  - Category: "Kategorie X" or a category name in the text; lead time: "N Minuten vorher" (N minutes before; rounded to the nearest value from 0/5/10/15/30/60/120/240), "halbe Stunde vorher" (half an hour before, 30), "viertel Stunde vorher" (a quarter of an hour before, 15), "N Stunden vorher" (N hours before, rounded, max 240 min); "Erinnerung an/aus" (reminder on/off), "ohne Erinnerung" (without reminder), "pünktlich" (on time), "mit Erinnerung" (with reminder).
  - Channels: "Vibration"/"vibrieren", "Sprachansage"/"Ansage"/"vorlesen"/"TTS", "Vollbild" (full screen), "Overlay", "ohne/keine Vibration" (no vibration); escalation: "Eskalation 4", "Stufe 4", "maximale Stufe 4" (0–5). Unrecognized details remain empty and are prefilled with defaults in the editor; without a title, "Neue Routine" (new routine) is suggested.
- **Period / start:** "März 2026" (March 2026), "Q2 2026", "im 2. Quartal" (in the 2nd quarter), "drittes Quartal 2025" (third quarter 2025), "KW 10 bis 20" (CW 10 to 20), "nächste Woche" (next week), "übernächste Woche" (the week after next), "nächstes Jahr" (next year), "ganzes Jahr" (whole year), "nächsten Monat" (next month), "ab KW 40" (from CW 40), "im März 2027" (in March 2027).
- **Scope of voice input:** tasks (name, duration, category, priority, recurrence, time window, reminder date/time, start date, tags), daily routines (see above), planning (period and start point). Recognition uses the system service `de-DE`; no audio data is stored or transmitted. Without available speech recognition, the microphone buttons open an input dialog with the same parser (in the daily header with a routine fallback hint).

---

## Permissions

| Permission | Purpose | Behavior without approval |
|---|---|---|
| `POST_NOTIFICATIONS` | Notifications (Android 13+) | No notifications; other channels (TTS/vibration, if permitted) remain possible |
| `SCHEDULE_EXACT_ALARM` | Exact alarms (Android 12+) | Inexact alarms + 15-minute watchdog |
| `USE_FULL_SCREEN_INTENT` | Full screen from level 3 (Android 14+) | Notification only |
| `SYSTEM_ALERT_WINDOW` | Overlay from level 4 | No overlay |
| `ACCESS_FINE/COARSE_LOCATION`, `ACCESS_BACKGROUND_LOCATION` | Geofence | No geofence; location stays local |
| `RECEIVE_BOOT_COMPLETED` | Restoration after reboot | Reminders only after opening the app again |
| `VIBRATE`, `WAKE_LOCK`, `FOREGROUND_SERVICE(_SPECIAL_USE)` | Vibration, waking up, overlay service | – |
| `android.permission.health.READ_BLOOD_GLUCOSE` | Read blood glucose values from Health Connect (read-only) | No Health Connect values; manual entry and CSV remain possible |
| `android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND` | Optional background sync for glucose alarms (only where Health Connect supports it) | Automatic sync only in the foreground (app open), otherwise manual; automatic alarms are limited accordingly |
| Document scan (camera) | Scan mail | No app permission needed: the ML Kit scanner runs in Google Play services and brings its own camera screen; the fallback uses the system camera intent (`ACTION_IMAGE_CAPTURE`) via a FileProvider. `CAMERA` is not in the manifest. |

**Health Connect**: The app declares the Health Connect permissions in the manifest, a `<queries>` declaration for `com.google.android.apps.healthdata` (Android 13 and older), and the required activity `HealthConnectRationaleActivity` including the `ViewPermissionUsageActivity` alias for the privacy/purpose page (Android 14+). Permissions are requested only in the diabetes screen via the Health Connect permission dialog. Health Connect is only read, never written; it requires Android 9+ (part of the system on Android 14+, with an installed/updated Health Connect app on older devices) and a sensor/glucose app that writes values to it. There is no direct NFC/Bluetooth connection to sensors: common CGM system protocols are vendor-specific and not publicly specified; direct drivers could not be tested safely without real sensors and would expose the app as part of a medical device. Health Connect is therefore the native sensor interface. Automatic syncs run in the foreground (while the app is open) and, with background permission, via WorkManager at the earliest about every 15 minutes; they are not a real-time CGM alarm. Without background permission (or if the Health Connect version does not support it), data syncs automatically while the app is open, or manually.

The app requests notification permission on first launch; all other permissions are explained in **Settings → Permissions & reliability** with status and a direct action.

Note: The included Play services/ML Kit libraries declare `ACCESS_NETWORK_STATE` and `INTERNET` in their AAR manifests. `INTERNET` is removed from the merged manifest via `tools:node="remove"` in the app manifest; `ACCESS_NETWORK_STATE` remains as a normal Play services permission. The merged manifest and the final release APK were checked: no `INTERNET`, no `CAMERA`. The full document scanner requires Google Play services (the module is provided by Play services); text recognition uses a bundled model and runs without network. Without Play services, the system camera fallback is available for single photos (more pages via "Scan more pages").

---

## Tests

`./gradlew testDebugUnitTest` – **191 tests, all green** (JUnit 4). For the desktop module: `./gradlew :desktop:test` – **209 tests, all green** (the same 191 domain tests + 18 store tests):

| Test class | Focus |
|---|---|
| `PeriodTest` | ISO weeks/53-week years, year boundaries, quarters, month-by-Thursday rule, `WeekListParser` |
| `RecurrenceCalculatorTest` | once, daily, weekly, every N weeks, monthly (month end, weekend shift), quarterly, yearly (29 Feb), CW filter across years, next occurrence |
| `PlanningEngineTest` | traffic-light thresholds 79.99 / 80 / 100 / 101 %, category overload with free overall capacity, red suggestion (extra time, moving, extension, splitting, permanent overload, 0-hour category), hints, Mode B (100 % threshold, minimality, CW constraints, year boundary, horizon, all infeasible reasons) |
| `EscalationPolicyTest` | snooze table, level increase and cap, channels, TTS master, vibration intensity, full screen from 3, overlay from 4, permission check, channel normalization |
| `QuietHoursTest` | daytime and midnight windows, start = end, calculation of quiet-hours end, global/custom/off resolution |
| `DependencyRulesTest` | cycle detection (direct/indirect/self), satisfaction once/recurring, missing prerequisites |
| `VoiceParserTest` | task, period, and start-CW commands, number words/durations, date/time, CW lists, priorities, fallbacks; routine commands (days, start time, duration, category, reminder on/off, lead time incl. half/quarter hour, hour cap and rounding to supported values, channels, escalation, fallback title) |
| `RhythmCalculatorTest` | weekdays as bitmask, week start, streaks (today open, missed scheduled day, weekday/weekend/Mon-Wed-Fri routines), weekly statistics, future values |
| `RoutineReminderCalculatorTest` | lead-time options and rounding to supported values, reminder time incl. previous day when crossing midnight, next reminder, 4-h grace, 5-s early tolerance, excluding the check-in day, search horizon |
| `DocumentDueRulesTest` | document due dates: open vs closed status, due today, overdue, "due" collection (today or overdue), null and future date (4 tests) |
| `TodayOverviewCalculatorTest` | Today overview: task counting and sorting (active, overdue, today, priority), limit with total count, routine check-ins and open routines, mail counts (today/overdue, done/archived ignored), edge cases for once done/due/overdue, copy name (8 tests) |
| `DefaultCategoriesTest` | seven default categories with names, icons, colors, weekly hours, and default durations; total 44 h/week |
| `DocumentUtilsTest` | title suggestion from OCR (first usable line, truncation, fallback), tag parsing (separators, `#`, duplicates, boundaries), OCR text merging |
| `DiabetesDomainTest` | unit conversion mg/dL ↔ mmol/L, input validation, threshold validation, status classification incl. target thresholds, freshness window, trend calculation, TIR/TBR/TAR/min/max/mean/GMI (incl. minimum count), alarm logic (off/stale, low/high/critical, cooldown, escalation, hysteresis both sides), CSV parsing (semicolon/comma/tab incl. decimal comma, German and ISO timestamps, separate date/time columns, header/headerless incl. note with header words, quoting, missing units, invalid values), CSV export roundtrip, dedupe ID |
| `HealthConnectSyncPolicyTest` | foreground and background rules for Health Connect syncs: minimum interval, first sync, clock moved back, missing permission, auto-sync off, background permission only when supported (10 tests) |
| `DesktopStoreTest` (module `:desktop`) | local JSON store: persistence roundtrip, category rules, task validation/one-time/recurring/filters/duplication, steps (validation, completion, reset, duplicate), dependencies (cycle check, delete cleanup, reminder gating and triggering), reminders with quiet hours and snooze, routines/check-ins, document filters, plans with `PlanningEngine`, glucose/CSV/statistics/settings/alarm state, settings/backup incl. dark mode and legacy JSON, preservation of corrupt data files, rejection of invalid backups (18 tests) |

Not included: instrumented UI/device tests and emulator runs (no emulator/device was available in the build environment). The Compose UI was therefore not visually checked; build and unit tests do not replace a device test of permission dialogs, alarms, full screen, overlay, and geofence. Also untested on real hardware: the Today overview on the Planner tab (tiles, navigation to Tasks/Daily/Mail, direct check-off of tasks and routines, minute ticker, and day change), the due-date filters of the mail list (Due/Overdue with counts), the Overdue filter and overdue chips of the task list, duplicating tasks in the editor, restoration of task reminders on app start including skipping already visible notifications, the new routine reminders (alarm triggering, notification actions, full-screen/overlay cards for routines, navigation from the notification, quiet-hours shift, reboot restoration, watchdog, voice input editor in the daily header, layout of the extended routine editor), the Room migration 3→4 (only SQL matching with exported schemas 3 and 4), the Room migrations 1→2 and 2→3 (only SQL matching with exported schemas 2 and 3), ML Kit document scanner (Google Play services), system camera fallback with FileProvider, on-device OCR, zoom viewer, and the entire diabetes module on device: Health Connect connection and permission dialogs (incl. background access and rationale page), periodic sync worker, automatic foreground syncs (app start, screen resume, 60-s polling), alarm notifications with sound/vibration/"Acknowledge", reaction to notification taps, CSV file picker via SAF, and the display of curve/statistics/dialogs. For the Windows version, the Swing UI was not started and `ZeitPlaner.exe` was not run under Windows (details in section "Windows version (desktop)").

---

## Assumptions made (the original prompt was cut off at "Berechnungsformel")

The task text ended after the heading "Berechnungsformel (dokumentieren & testen):". All of the following points were not specified and were deliberately defined, documented, and made testable:

1. **Capacity per category** instead of a shared time budget; overall utilization follows the formula Σ demand ÷ Σ available time, but considers only categories with selected tasks. The overall traffic light is the worst category or the overall utilization.
2. **Traffic light thresholds** exact: < 80 % green, 80–100 % yellow, > 100 % red; 100 % is still yellow ("Feasible, but tight").
3. **Mode B** accepts any period without overload (green or yellow) as realistic; search horizon 1–53 weeks; CW constraints of one-time tasks must be met as a condition, not just as a hint.
4. **Month window** via the Thursday rule (ISO week ownership) and **quarters** with 13 weeks or CW 40–end of year.
5. **One-time tasks** always count as 1 occurrence in the Mode A period (with a hint if the CW differs); completed one-time tasks are excluded from planning and selection; recurring tasks remain open even after one occurrence is completed.
6. **Recurrences** shift weekly and longer rhythms by at most 6 days to the next allowed weekday or the weekend; daily only filters.
7. **Default categories** have default weekly hours (4/3/3/2/2/20/10 h) and default durations (30/20/45/60/30/120/60 min); they are editable but not deletable; custom categories only deletable when no task is assigned.
8. **Channels**: notification is always active with any non-empty channel selection (base for actions); the other channels are true opt-in. TTS also has a global master switch.
9. **Escalation mechanics**: snooze table `[10, 5, 3, 2, 1, 1]` minutes, level +1 per snooze up to the task maximum, vibration intensity `max(1, level)`, full screen from level 3, overlay from level 4, TTS at all levels when the channel is selected.
10. **Dependencies** are satisfied as soon as a one-time prerequisite is completed or a recurring prerequisite has been completed at least once; waiting reminders wait and are rescheduled immediately when the prerequisite is completed.
11. **Voice input** uses the system speech recognition (`de-DE`) and a deterministic German parser; if recognition is missing, a text input fallback appears. The scope covers tasks, planning (period/start point), and since 1.2.0 also daily routines including reminder lead time, channels, and escalation level; unrecognized fields stay at default values in the editor.
12. **Storage/backup**: local Room database + DataStore; Android auto backup is enabled (`allowBackup=true`). Only the Room database, DataStore, and SharedPreferences are backed up (including routines, check-ins, and reminder fields); scan images are excluded. No data is transmitted over the Internet; there is no `INTERNET` permission and no own cloud.
13. **Signing**: release builds are signed with a local keystore generated by the script (not in the repository, certificate `CN=ZeitPlaner, OU=Mobile, O=ZeitPlaner, C=DE`). The release script checks the signature with `apksigner` and aborts if `apksigner` is missing, the signature is a debug signature (`CN=Android Debug`), or the certificate is unexpected; such a faulty APK is not copied to `dist/`. Without `keystore.properties`, Gradle signs local release builds with the debug key for local tests only; these are not intended for distribution.
14. **Icons**: category icons are emoji characters (system emoji font); the launcher icon and UI symbols are custom vector drawings or Material Icons (Apache 2.0). The CC BY 4.0 attribution is in `NOTICE`.
15. **Task steps**: optional, max 30 per task, title up to 140 characters, duration 5–600 min each; steps have no own reminders. The last open step completes the task; for recurring tasks, steps reset for the next occurrence, and likewise when reopening a one-time completed task. Direct completion via checkbox remains possible.
16. **Daily routines**: name, days (Mon–Sun, at least one day), start time 00:00–23:59, duration 5–600 min, optional category, note up to 600 characters. Check-off is allowed for today and past days, locked for future days; the streak counts consecutive scheduled days (today stays open until the end of the day, missed past scheduled days reset the streak to 0, unscheduled days do not interrupt it). Since 1.2.0, reminders are optional per routine and off by default; existing routines remain check-in only. See section "Daily routine reminders" and assumption 27.
17. **Document scanner & OCR**: ML Kit Document Scanner in full mode, JPEG output only, page limit 20, gallery import allowed; each page is stored as a high-resolution JPEG in `filesDir/scans/` (the app does not recompress; previews are scaled down in memory only). OCR uses the bundled Latin model (offline, without network) and is limited to Latin script; handwriting, small print, or poor photos may yield incomplete text. Without Google Play services or the scanner module, the fallback opens the system camera for a photo; more pages can be added in the editor.
18. **Document management**: due dates are purely informational and do not create reminders or a link to tasks. The title suggestion uses the first OCR line with at least three letters/digits (max 80 characters), otherwise "Scan vom TT.MM.JJJJ, HH:MM" (scan from DD.MM.YYYY, HH:MM). Status values: New, To do, Waiting, Done, Archived. There is no PDF export. When deleting a document or removing a page, the associated image files are deleted. Scan images are not in the backup rules (only database, DataStore, SharedPrefs); the OCR text and metadata are in the database.
19. **Navigation**: five bottom tabs (Planner, Tasks, Daily, Plan, Settings); the mail area opens via the "Mail" button (German "Post") in the task header and still shows the bottom navigation with a back arrow; the document editor hides the bottom navigation. The diabetes screen opens via the "Glucose & alarms" card in the "Daily" tab (German "Alltag"), hides the bottom navigation, and has a back arrow; a tap on a glucose alarm notification opens it directly.
20. **Diabetes management architecture**: Health Connect serves as the primary sensor bridge (read-only), supplemented by manual entry and CSV. No proprietary sensor BLE protocols (e.g. Libre/Dexcom), Nightscout, or cloud are integrated because that would require `INTERNET` and vendor-specific stacks. NFC/Bluetooth drivers for individual sensors are not rebuilt either: the protocols of common CGM systems are proprietary, partly encrypted, and firmware-dependent; such drivers could not be tested safely without real sensors, and direct sensor access with glucose alarms carries medical device regulatory risk. Health Connect therefore remains the sensor interface. Not every sensor app writes to Health Connect; without such an app, manual entry/CSV remain.
21. **Health Connect SDK**: `connect-client:1.1.0-alpha08` is pinned because it contains `BloodGlucoseRecord`/`BloodGlucose` and builds with `compileSdk 34`/AGP 8.5.2; an upgrade to stable `1.1.0` would require `compileSdk 36`, AGP ≥ 8.9.1, and a newer Gradle/SDK platform. The pre-release is used only for status query, permission check, and paginated reading; errors are caught and shown as a status message.
22. **Glucose defaults**: canonical storage in mg/dL, display mg/dL by default (switchable to mmol/L), plausible range 20–600 mg/dL. Default thresholds 54/70/180/250 mg/dL; alarms **off** by default, automatic sync **on** by default, repeat 15 min by default. Configurable threshold ranges 35–100 / 45–150 / 120–350 / 180–450 mg/dL in strictly ascending order; repeat 5–240 min.
23. **Alarm behavior**: only fresh values (≤ 30 min) trigger; 5 mg/dL hysteresis; escalation within an episode immediately; repeat after cooldown; "Acknowledge" restarts the cooldown. High-priority notification with alarm sound, vibration pattern, public lock screen preview, and "Acknowledge" action; no own full-screen alarm and no TTS announcement for glucose (deliberately kept lean). Without notification permission, no alarm is shown; the diabetes screen then warns visibly.
24. **Health Connect sync**: first sync last 29 days, afterwards `max(now − 28 days, last sync − 6 h)`; no history permission for data older than 30 days. Pagination up to 30 pages of 1000 records. Only values 20–600 mg/dL are imported. Automatic worker every 15 min when enabled and permissions are present; the system may delay runs. In addition, the app syncs automatically in the foreground when auto-sync is enabled and read access is granted (app start/foreground, diabetes screen on open/resume and every 60 s while visible), at most once every 30 s; the rules live in `HealthConnectSyncPolicy`. Deletion in ZeitPlaner does not delete Health Connect data; already deleted values may reappear in a later sync if they are within the query window.
25. **CSV**: export with BOM and semicolon; import recognizes `;`, `,`, tab, optional headers, and various date formats; the unit must be evident from the column, value suffix, or header, otherwise the row is skipped. File size max 2 MB. Export values in mmol/L are rounded to 1 decimal place (so re-import is about ±0.9 mg/dL). CSV import is not validated as a medical data source; each row is only validated for format and plausible range.
26. **Medical safety**: ZeitPlaner is not a medical device and gives no dosing or therapy recommendations. GMI is an estimate from the mean (from 12 readings) and does not replace a laboratory HbA1c; time in range is based only on locally stored values. Alarms do not replace an approved CGM/sensor alarm system or medical advice; in case of symptoms, seek medical help or call 112 in an emergency. The text is visible in the diabetes screen, in the Health Connect rationale, and in alarm texts.
27. **Routine reminders (1.2.0)**: off by default, opt-in per routine; lead time 0/5/10/15/30/60/120/240 min (0 = at start; lead time may cross midnight into the previous day); channels notification (always base) plus optional TTS, vibration, full screen, overlay; geofence excluded. Maximum escalation 0–5 (default 3, prefilled from the settings default); "Later" uses the snooze table `[10, 5, 3, 2, 1, 1]`, raises the level up to the maximum; "Done" adds a check-in for the routine day (even if a large lead time delivers before midnight) and schedules the next day. Global quiet hours apply without raising the level; missed reminders over 4 h are skipped, at most 5 s early are rescheduled; manual check-ins for the reminder day cancel the alarm, unchecking schedules anew from now. Changes to name/channels/maximum level/category with an active alarm deliver it again; changes to days/start/lead time/on-off schedule anew; deletion cancels alarm, notification, overlay, and TTS. Unchecking any historical check-in leaves active or postponed alarms untouched; only a still-upcoming, earlier appointment for the unchecked day is scheduled again. "Done" only acts on an active alarm (no double check-ins for following days).
28. **Routine migration**: `MIGRATION_3_4` adds eight columns with defaults (`reminderEnabled=0`, `reminderLeadMinutes=0`, `channels=1`, `maxEscalation=3`, `isReminderActive=0`, `escalationLevel=0`, `reminderAt=NULL`, `reminderDay=NULL`); existing routines and check-ins stay unchanged. Schema 4 is exported and matched against the migration SQL; a device migration test was not possible due to the lack of an emulator.
29. **Voice input for routines**: the parser is deterministic and German; it recognizes the forms documented in "Voice input (examples)". Unrecognized details remain `null` so the editor sets defaults; without a name, "Neue Routine" (new routine) is prefilled. Speech recognition itself depends on the system service and may switch to the keyboard fallback if the service is missing; free-text interpretation outside the patterns does not take place.
30. **Backup and signing rules (1.2.0)**: backup includes the Room database (incl. new routine reminder fields), DataStore, and SharedPreferences, but no scan images; alarms/WorkManager are not backed up but rescheduled locally. The release script verifies with `apksigner`, rejects debug signatures and foreign certificates, and removes the copy from `dist/` on failure; keystore and passwords remain excluded from Git. Release APKs are checked for missing `INTERNET`/`CAMERA` permission.
31. **Today overview, overdue filter, and duplication (1.3.0)**: "Today" shows at most three tasks (order: active reminder, overdue, due today, then reminder time and descending priority) and at most three open routines; tile counts count all matching entries (task tile: all tasks due today and overdue). Overdue means: open task with reminder time before today's start of day in the local time zone (completed one-time tasks never count; active reminders count as due now, not overdue). Documents are due when due date ≤ today and status is neither Done nor Archived. When duplicating, category, description, reminder channels, dependencies, tags, and step sequence are kept; steps start open, the copy is unsaved and gets a new ID only on "Save" (without the original's plan links). The name ends with " (Kopie)" or " (Copy)"; if the reminder time is in the past or exactly now, it is moved to the next quarter-hour grid (from 23:45 to the next day 00:00).
32. **Direct check-off, Today ticker, and mail due-date filter (1.4.0)**: the Today card has its own ViewModel state (`TodayViewModel`) and updates via a minute ticker; the year planner is recalculated only by task and plan data. A check-off on the Today card closes a one-time task or, for a recurring task, records the current occurrence and schedules the next date; the completion switch is centralized in `TaskRepository.completeTask`, and protection against double taps prevents skipping several occurrences. The mail tile opens the mail list directly with the "Due" filter when documents are due today or overdue. In the mail list, "Due" means open and due date today or earlier, "Overdue" means open and due date before today; done and archived documents never count. Status, due-date, and search filters work together; the counts refer to all documents regardless of search and filters. The mail list also uses the minute ticker and thus switches to the new day after one minute at the latest.

33. **Release 1.4.1**: This release bundles the automatic foreground Health Connect syncs (see assumption 24 for details) and the portable Windows version (own local JSON backup, no import of the Android database; deliberate limits see section "Windows version (desktop)"). Release APK: `dist/ZeitPlaner-v1.4.1-release.apk` (versionCode 6, versionName 1.4.1); Windows package: `dist/ZeitPlaner-v1.4.1-windows-x64.zip`.
34. **Release 1.5.0**: The Windows version adds task steps (max. 30, 5–600 min, progress, “Complete step”, last step completes the task), task dependencies (cycle check, reminder gating, triggering dependent reminders, cleanup on delete), and a light/dark mode stored in the JSON file; older JSON files remain readable with empty steps/dependencies and light default. Android gets the version bump to 1.5.0 (versionCode 7). Checked: 191 Android tests and 209 desktop tests (191 domain + 18 store) without failures, APK signature and permissions (no `INTERNET`/`CAMERA`), ZIP self-test, PE header, embedded JAR, and ZIP integrity. Release APK: `dist/ZeitPlaner-v1.5.0-release.apk` (45,687,452 bytes, SHA-256 `afaf3edd134a7c5ae1519a0ed4ebaa60b45c253419a991014af601e03c389750`); Windows package: `dist/ZeitPlaner-v1.5.0-windows-x64.zip` (51,231,243 bytes, 387 files, SHA-256 `38db8950680acac292457a8e5df6357ae01eda1365986019b3176bd48f42b47a`).

---

## Licenses

- Code: **MIT** – see [LICENSE](LICENSE)
- Icons: **CC BY 4.0** for the ZeitPlaner icons, **Apache 2.0** for Material Icons – see [NOTICE](NOTICE)
- ML Kit Document Scanner & Text Recognition: **Google APIs Terms of Service / ML Kit Terms** – see [NOTICE](NOTICE)
- AndroidX Health Connect (`connect-client`): **Apache License 2.0** – see [NOTICE](NOTICE)
- Windows package: FlatLaf and kotlinx.serialization (**Apache 2.0**), Eclipse Temurin 17 JRE (**GPLv2 with Classpath Exception**), Launch4j (**BSD 3-Clause**) – notices in the ZIP under `THIRD-PARTY-NOTICES.txt` and `runtime/legal/`
