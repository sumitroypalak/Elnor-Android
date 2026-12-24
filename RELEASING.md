# Releasing Elnor

Two kinds of releases live on the [Releases page](https://github.com/sumitroypalak/Elnor-Android/releases):

| Release | Made when | Name of the APK | Replaced later? |
| --- | --- | --- | --- |
| **`latest`** (pre-release) | after every change on `main` | `Elnor-release.apk` | yes, by the next build |
| **`v1.0.0`, `v1.1.0`, ...** | when the owner publishes a version | `Elnor-1.0.0.apk` and `Elnor-1.0.0.apk.sha256` | never |

Both are built and signed by GitHub Actions with the release key from the repository secrets. This file describes how to publish a version.

## Version numbers

The version is written in one place: `versionCode` and `versionName` in `app/build.gradle.kts`. The version shown in Settings and in the crash report is read from there.

- `versionName` is the number people see: `MAJOR.MINOR.PATCH`, for example `1.0.1` (a bug fix), `1.1.0` (new features), `2.0.0` (big changes). A test version looks like `1.1.0-beta.1`.
- `versionCode` is a whole number that **must go up by at least 1 with every release**. Android refuses to update an app to a lower `versionCode`.
- The release tag is always `v` + `versionName` (`versionName = "1.0.1"` is tag `v1.0.1`). The workflow stops with an error when they differ.

## Publish a version

1. **Raise the version in a pull request.** Change `versionCode` and `versionName` in `app/build.gradle.kts` (on the GitHub website: open the file, tap the pencil, choose "Create a new branch" and open the pull request). Wait for the build to pass and merge it. `main` is protected, so this cannot be skipped.
2. **Start the release.** Actions > **Build Elnor APK** > **Run workflow**. Keep the branch `main`, type the version in **release_version** (for example `1.0.1`) and run it.
   With a computer you can tag instead: `git tag v1.0.1 && git push origin v1.0.1`.
3. After a few minutes the release **Elnor 1.0.1** is on the Releases page with the signed APK and its checksum, and the tag `v1.0.1` points at the released commit. The README link "Download the latest version" shows it automatically.
4. Optional: open the release and tap the pencil to improve the notes. For versions after the first one, the list of merged pull requests since the previous version is added to the notes by itself.

The workflow checks before it builds: the version looks like `1.2.3`, it matches `versionName`, the tag does not exist yet, the release key is available and (for a pushed tag) the commit is on `main`. A failed check stops the run and publishes nothing.

A release made by hand on the website (Releases > Draft a new release, with a new tag like `v1.0.1`) also works: the APK and checksum are added to it once the build is done.

## If something is wrong with a release

- Do not reuse a version number for a different build. Fix the problem and publish the next version (`1.0.2`).
- A release that was never meant to exist can be removed: open it, delete the release, then delete its tag (Code > Tags). Do this early, before anyone has installed it.

## The release key

Releases are signed with the key stored in the repository secrets `RELEASE_KEYSTORE_BASE64`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS` and `RELEASE_KEY_PASSWORD`. Keep the key file and its password in a safe place outside the repository. If the key is lost, nobody can update the installed app any more: everyone must uninstall it and install a build with a new key.
