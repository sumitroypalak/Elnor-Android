<div align="center">

# Elnor

**A fast, private, offline note-taking app for Android.**

Write notes, checklists and tasks with Markdown, organize them with tags and collections, and keep them safe behind an encrypted database and an app lock. No account, no ads, no tracking, and no internet permission at all.

[![Build](https://github.com/sumitroypalak/Elnor-Android/actions/workflows/android.yml/badge.svg)](https://github.com/sumitroypalak/Elnor-Android/actions/workflows/android.yml)
[![License: GPL v3](https://img.shields.io/github/license/sumitroypalak/Elnor-Android)](LICENSE)
![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)

[**⬇ Download the latest version**](https://github.com/sumitroypalak/Elnor-Android/releases/latest) · [All releases](https://github.com/sumitroypalak/Elnor-Android/releases) · [Report a bug](https://github.com/sumitroypalak/Elnor-Android/issues)

</div>

<!-- Screenshots: add them here, e.g. a row of <img src="docs/screenshots/home.png" width="22%"> -->

## Highlights

- **Private by design.** The app has no internet permission, so your notes never leave the phone unless you export them yourself.
- **Encrypted database.** Notes are stored in a SQLCipher (AES-256) database. The key is generated on the device and protected by the Android Keystore.
- **App lock and locked notes.** Unlock with fingerprint, face or the phone's screen-lock PIN. Single notes can be locked on top of that.
- **Real Markdown.** Bold, headings, lists, checklists with tappable boxes, a reading preview, `[[links between notes]]` and `#tags`.
- **Notes, tasks and collections** in one place, with reminders for tasks.
- **Modern Material 3 Expressive design.** Dynamic color, light, dark and pure-black (AMOLED) themes, springy motion, shapes that change when pressed or selected, a floating format toolbar, a "+" menu (note / checklist / voice note), tablet and foldable layouts, and Google-style predictive back.
- **Free software.** Licensed under the GNU GPL v3.0. Read it, build it, change it.

## Download and install

1. On your phone, open the **[latest release](https://github.com/sumitroypalak/Elnor-Android/releases/latest)** and download the **`Elnor-<version>.apk`** file under "Assets".
2. Open the downloaded file. If Android asks, allow your browser or file manager to **install unknown apps** (Settings > Apps > Special access > Install unknown apps).
3. Tap **Install**.

Requirements: **Android 8.0 (API 26) or newer.**

Every release has a version number (`v1.0.0`, `v1.1.0`, ...) and stays on the [Releases page](https://github.com/sumitroypalak/Elnor-Android/releases) for good. Next to each APK there is a `.sha256` file, so you can check that the download is intact.

**Latest build (for testers).** The pre-release called [`latest`](https://github.com/sumitroypalak/Elnor-Android/releases/tag/latest) is rebuilt from the `main` branch after every change. It has the newest features but may be less tested, and it is replaced by the next build, so it has no version number.

**Notes on updates**

- Every release and every `latest` build is signed with the same release key, so a new APK installs over the old one and keeps your notes. If you previously installed a build signed with a different key (for example a debug build), Android refuses to update it: back up your notes (Settings > Backup & restore), uninstall the old app once, install the new one and restore.
- Backup & restore saves one `.zip` file with notes, tasks, collections, photos and voice notes. Older `.json` backups can still be restored.

## Features

### Writing

- **Markdown formatting** with buttons above the keyboard: bold, headings, bullet and numbered lists. The formatting is plain text in the note (`**bold**`, `# Heading`, `- item`), so a note opens fine in any Markdown app.
- **Checklists** (`- [ ] milk`, `- [x] eggs`). Tap the boxes in the editor or in the preview to tick items; the change is saved at once.
- **Links between notes:** write `[[Name of a note]]` or pick a note from a list. Tap the link to open it, or create the note if it does not exist yet.
- **Photos:** add pictures from the camera or the gallery (button under the note, or the three-dot menu > "Add photo"), up to 10 per note. They show as a row under the title; tap one to see it full screen (swipe for the next, double tap to zoom, bin button to remove). No permission is needed. A photo is shrunk to at most 2048 px, saved again as JPEG (this drops the location and time of the original) and stored encrypted. Photos are not in Share, Print or the Markdown export yet.
- **Voice notes:** record your voice into a note (microphone button under the note, the three-dot menu > "Record voice note", or "+" > "Voice note" on the Notes tab, which starts recording in a new note at once), up to 10 per note and 10 minutes each. They show as rows under the title with play / pause, a wavy progress bar (the wave moves while it plays) and a bin button. Elnor asks for the microphone permission the first time. Turning the phone does not stop it. The recording stops (and is kept) when you leave the app, because Android does not allow recording in the background. The sound is stored encrypted. Music of other apps pauses while you record or play a voice note. Voice notes are not in Share, Print or the Markdown export yet.
- **Preview** (eye button): a clean reading page with headings, lists and tappable web links, e-mail addresses and phone numbers.
- **Tags:** write `#work` or `#কাজ` anywhere in a note. A row of tag buttons on the home screen filters your notes.
- **Find in note** (three-dot menu) with highlighted matches and a counter, **Undo / Redo**, word and character count, "last edited" time, and auto-detected links with Open, Email and Call actions.
- Full **Bengali** support everywhere: typing, search, word count, find in note, tags and printing.

### Organizing

- **Pin** (in a note: three-dot menu), **archive**, **sort** (date or title), **list or grid** view and **multi-select** with bulk actions.
- **Trash** with Undo for deletions and automatic deletion after 7, 30 (default) or 90 days.
- **Collections:** folders for both notes and tasks.
- **Tasks** with check boxes, deadlines and filters (All / Active / Completed), plus optional **reminders** that survive a phone restart; one missed while the phone was off is shown after it starts again. For a reminder at the exact minute, Android 12+ needs the **Alarms & reminders** permission (off by default from Android 14); Elnor shows an **Allow** button under the reminder when it is missing. Without it the reminder may arrive late.

### Sharing and export

- Share, copy, or **save a note as `.txt` or `.md`**.
- **Import `.txt` and `.md` files** (Settings > Backup & restore > Import text files), several at once; UTF-8, up to 500 KB each.
- **Print or save as PDF** through Android's own print screen.
- **Save text and photos from other apps:** "Share" > Elnor (up to 10 photos make one note), or "Save to Elnor" in the text-selection menu.
- **Quick note:** a launcher shortcut and a Quick Settings tile open an empty note at once.

### Look and feel

- Material 3 design with a **light**, **dark** and **pure black (AMOLED)** theme, optional **dynamic color** (Android 12+) and three font sizes.
- **Adaptive layouts** for tablets and open foldables: note list and editor side by side.
- **Predictive back** in the style of Google's apps (Android 14+), smooth list and screen animations, and haptic feedback. Animations follow the phone's "Remove animations" setting.

## Security and privacy

| Protection | How it works |
| --- | --- |
| **No network** | The app does not request the `INTERNET` permission. It cannot upload anything. |
| **Encrypted notes database** | The Room database is encrypted with [SQLCipher](https://www.zetetic.net/sqlcipher/) (AES-256). A random 32-byte key is generated on first start and wrapped with an AES-256-GCM key kept in the Android Keystore. A database from an older version is migrated automatically and verified (integrity check and row counts) before the old file is erased. If the app is closed in the middle of the migration, the old database is restored at the next start and migrated again. |
| **Encrypted settings** | The recent searches and the list of locked notes are stored encrypted with the same Keystore key, not as plain text in the app's settings. |
| **Encrypted photos** | Every photo of a note is a separate file encrypted with AES-256-GCM. Its key is derived from the database key, so it is protected by the Android Keystore too. The location data of a photo is removed when it is added. A camera photo is briefly an unencrypted file in the app's private cache; it is deleted after it is added, and one left behind is removed at a later app start once it is over an hour old. |
| **Encrypted voice notes** | Every voice note is a separate file encrypted with AES-256-GCM. Its key is derived from the database key (another label than the photos), so it is protected by the Android Keystore too. While a recording runs, the sound is in a temporary file in the app's private cache; it is encrypted and that file is deleted the moment you stop. A file left by a crash is deleted when the app starts. Playing decrypts into memory only. |
| **Microphone** | Used only while the recording window is open. Nothing is recognized or sent anywhere: the sound never leaves the phone. |
| **App lock** | Fingerprint, face or the phone's own screen-lock PIN (Settings > App lock), immediately, after 1 minute or after 30 minutes. Elnor has no PIN of its own. |
| **Locked notes** | A single note can be locked: its text is hidden in every list, excluded from search and tags, and opening it asks to unlock first. |
| **Screen protection** | While the App lock is on or a locked note is shown, screenshots and screen recording are blocked and the Recent Apps preview is blank. |
| **No cloud backup** | `allowBackup` is off and the data-extraction rules exclude everything, so notes are not copied to Google Drive or through `adb backup`. |
| **Signed releases** | Release APKs are built by GitHub Actions and signed with a private release key that is never stored in the repository. |

**Limitations you should know about**

- **Backup and export files are not encrypted.** The `.zip` backup, `.txt`, `.md` and PDF exports are plain files; keep them somewhere safe. Saving a backup that contains locked notes asks you to unlock first.
- The App lock relies on the phone's screen lock. Anyone who knows your phone's PIN can open the app.
- Encryption protects the data at rest. It cannot protect against a rooted or compromised phone, or malware running while the app is unlocked.
- If the Android Keystore key is lost (for example after some system resets or restores), the encrypted database cannot be read. Make regular backups.
- Elnor has not had an independent security audit.

Found a vulnerability? Please report it privately through the repository's **Security > Report a vulnerability** page instead of opening a public issue.

## Build from source

Requirements: **JDK 17** and the **Android SDK** (platform 36). No other setup is needed; the Gradle wrapper downloads the rest.

```bash
git clone https://github.com/sumitroypalak/Elnor-Android.git
cd Elnor-Android

./gradlew assembleDebug          # debug APK:  app/build/outputs/apk/debug/
./gradlew testDebugUnitTest      # unit tests on the JVM
./gradlew connectedDebugAndroidTest   # instrumented tests (emulator or device)
```

A debug build is signed with the public key `app/debug.keystore`, which is meant for development only. To produce your own signed release build, point these environment variables to a keystore of your own and run `./gradlew assembleRelease`:

```bash
export ELNOR_KEYSTORE_FILE=/path/to/your.jks
export ELNOR_KEYSTORE_PASSWORD=...
export ELNOR_KEY_ALIAS=...
export ELNOR_KEY_PASSWORD=...
```

Without these variables `assembleRelease` still builds, but the APK is unsigned.

### Tech stack

| | |
| --- | --- |
| Language | Kotlin 2.0, Java 17 target |
| UI | Jetpack Compose, Material 3 |
| Storage | Room 2.6 on top of SQLCipher (`sqlcipher-android`) |
| Security | Android Keystore, AndroidX Biometric |
| Background work | AlarmManager for task reminders |
| Build | Android Gradle Plugin 8.9, `minSdk` 26, `targetSdk` and `compileSdk` 36 |
| Tests | JUnit and kotlinx-coroutines-test on the JVM, AndroidX Test on an emulator |

All code lives in a single `app` module (`app/src/main/java/com/elnor/app/`). Related files share a name prefix (`AppLock*`, `Note*`, `Collection*`, `Database*` and so on), and every user-visible animation takes its timing from `Motion.kt`.

### Continuous integration

| Workflow | What it does |
| --- | --- |
| [`android.yml`](.github/workflows/android.yml) | On every push to `main` and every pull request: unit tests and a build. On `main` it also publishes the signed APK as the `latest` pre-release. A version tag such as `v1.0.0` (or a manual run with a version number) publishes a permanent, versioned release. See [RELEASING.md](RELEASING.md). |
| [`instrumented.yml`](.github/workflows/instrumented.yml) | Runs the instrumented tests (including the database-encryption tests) on an Android 14 emulator. Runs manually and on pull requests that touch the database or the tests. |

## Contributing

Bug reports, ideas and questions are welcome in the [issue tracker](https://github.com/sumitroypalak/Elnor-Android/issues). Please open an issue to discuss a change before you start working on a pull request. The `main` branch is protected: all changes go through a pull request, and the build must pass.

## License

Copyright (C) 2026 Sumit Roy (sumitroypalak)

Elnor is free software, licensed under the GNU General Public License v3.0 (see [LICENSE](LICENSE)). You may use, study, share and change it. If you share a changed version, you must share its source code under the same license. There is no warranty.

The libraries Elnor uses (Jetpack Compose, Material 3, Room, SQLCipher and others) have their own licenses, listed in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
