# Third-party notices

Elnor itself is licensed under the GNU General Public License v3.0 (see [LICENSE](LICENSE)).

The app is built with the open-source libraries below. Their code is not part of this repository: it is
downloaded by Gradle when the app is built, and it is included in the APK. Each library belongs to its
authors and is used under its own license.

## Libraries in the app (Apache License 2.0)

| Library | Used for | Authors |
| --- | --- | --- |
| Jetpack Compose (UI, Material 3 including its expressive components, Material Icons Core) | the screens and the design | Google LLC / The Android Open Source Project |
| AndroidX Core KTX, Activity Compose, Fragment | the activity, back handling | Google LLC / The Android Open Source Project |
| AndroidX Lifecycle (runtime, ViewModel, SavedState) | state of the screens | Google LLC / The Android Open Source Project |
| AndroidX Biometric | the fingerprint / face / screen-lock check of the App lock | Google LLC / The Android Open Source Project |
| AndroidX Room (runtime, KTX) | the notes database | Google LLC / The Android Open Source Project |
| kotlinx.coroutines (Android) | background work | JetBrains s.r.o. and Kotlin contributors |
| Kotlin standard library | the Kotlin language | JetBrains s.r.o. and Kotlin contributors |

The full text of the Apache License 2.0 is in [LICENSES/Apache-2.0.txt](LICENSES/Apache-2.0.txt) and at
<https://www.apache.org/licenses/LICENSE-2.0>.

## SQLCipher (database encryption)

| Library | Used for | Authors |
| --- | --- | --- |
| SQLCipher for Android (`net.zetetic:sqlcipher-android`, Community Edition) | encrypts the notes database (AES-256) | Zetetic LLC |

SQLCipher is licensed under a BSD-style license, see <https://www.zetetic.net/sqlcipher/license/>. It includes
SQLite (public domain) and the cryptographic code it is built with (see the SQLCipher license page).

## Only used to build or test (not in the APK)

- Room compiler and KSP (Kotlin Symbol Processing): Apache License 2.0, run while building.
- JUnit 4 (Eclipse Public License 1.0) and org.json (JSON License), kotlinx-coroutines-test, AndroidX Test:
  used by the tests only.

The exact versions are in `app/build.gradle.kts`.
