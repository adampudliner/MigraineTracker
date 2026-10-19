# Headache Tracker (Android)

A fully offline Android app for logging headaches and migraines, with analytics, an
encrypted backup/restore, and doctor-ready PDF/CSV reports.

## Features

- **Log episodes**: headache or migraine, start and end time (or mark as ongoing and end it
  later with one tap), severity from 1 to 10, known triggers, treatments with how much they
  helped, and notes. You can add your own triggers and treatments, and the app offers them again
  next time.
- **Interactive pain map**: tap regions on a sketch of the head, neck and back in **front, back,
  left and right** views. There are 32 regions, including the left and right top of the head,
  temples, behind the eyes, sinuses,
  jaw/TMJ, ears, base of the skull, neck, trapezius, shoulders, spine, and upper and lower back.
- **Analytics** for the last 30 days, 90 days, 1 year or all time:
  - duration (average, median, shortest and longest) for each type
  - episodes per month
  - triggers, pain locations and treatments, each with average severity and duration
  - a body heat-map and left/right/both-sides breakdown
  - severity, time of day and day of week
- **Doctor report (PDF)** containing summary tables, the heat-map, trigger, location and treatment
  tables, and an optional episode log with notes. **CSV export** for spreadsheets.
- **Encrypted backup & restore**: one password-protected file (PBKDF2-SHA256 + AES-256-GCM).
  Import can merge, skipping duplicates, or replace all data.

## Privacy design

| Measure | Where |
|---|---|
| Data stored only in the app-private Room/SQLite database (Android sandbox, so other apps cannot read it) | `data/AppDatabase.kt` |
| No `INTERNET` / network permissions (actively removed from merged manifest) | `AndroidManifest.xml` |
| Android cloud backup & device-to-device transfer disabled | `allowBackup=false`, `res/xml/data_extraction_rules.xml` |
| No exported content providers or services; only the launcher activity is exported | merged manifest |
| Exports only through the system file picker, where you choose each destination | `ui/settings/SettingsScreen.kt` |
| Backups are always encrypted; wrong passwords and tampering are detected | `export/BackupCodec.kt` |
| Optional screenshot/screen-recording block (`FLAG_SECURE`, on by default) | Data & reports → Privacy |

PDF and CSV reports are not encrypted, because a doctor has to be able to open them. Share them
with care.

## Building

Requirements: JDK 17 and Android SDK 35. Opening the folder in Android Studio is the easiest way
to build.

Command line:

```powershell
$env:JAVA_HOME = "<path to JDK 17>"
.\gradlew.bat assembleDebug        # app\build\outputs\apk\debug\app-debug.apk
.\gradlew.bat testDebugUnitTest    # unit tests (backup crypto, analytics, body-map hit testing)
```

### Installing on your phone

1. On the phone, enable **Developer options** and then **USB debugging**.
2. Connect the phone over USB and run `adb install app\build\outputs\apk\debug\app-debug.apk`.
   `adb` is in `<sdk>\platform-tools`.

You can also copy the APK to the phone and open it there. Android will ask you to allow installs
from that source.

For a release build, create your own signing key in Android Studio (**Build → Generate Signed
App Bundle / APK**). Do not commit keystores to source control.

**Important:** Uninstalling the app deletes all of its data. Export an encrypted backup before
you uninstall or change phones.

## Project layout

```
app/src/main/java/com/migrainetracker/
  data/        Episode entity, Room database, repository, preset triggers/treatments
  bodymap/     Body-region geometry (shared by UI and PDF) + Compose sketch
  analytics/   Pure-Kotlin statistics
  export/      Encrypted backup codec, PDF/CSV report generator
  ui/          Compose screens: log, editor, analytics, data & reports
```
