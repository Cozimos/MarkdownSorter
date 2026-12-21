# Markdown Sorter & Cleaner (Android)

Android source project for sorting and cleaning Markdown chapter files. The project is configured for **32-bit ARM (`armeabi-v7a`) devices running Android 8.0 (API 26) or newer**.

## Features

1. Imports multiple `.md` files through Android's document picker.
2. Imports the supplied spam-pattern `.txt` file. Each non-empty line is treated as one Java regular expression; lines beginning with `#` are ignored.
3. Removes matches from chapter titles and bodies using the imported regular expressions.
4. Parses chapters beginning with `## `, removes repeated title blocks at the beginning of chapter bodies, deduplicates chapters, and sorts numbered chapters numerically before unnumbered titles.
5. Saves the processed result as a Markdown file.
6. Exports the imported regex list as a plain `.txt` file.

Original Markdown files are read only and are not overwritten.

## Android compatibility and ABI

- Minimum Android version: **Android 8.0 (API 26)**
- Target SDK: 35
- ABI: **armeabi-v7a only (32-bit ARM)**
- Java/Kotlin target: 17
- Android Gradle Plugin: 8.7.3
- Gradle: 8.9

This APK is not configured for `arm64-v8a`, x86, or x86_64. It is intended for 32-bit ARM Android devices.

## Build on GitHub

The included workflow is `.github/workflows/android.yml`.

1. Create a GitHub repository and push this project to the `main` branch.
2. GitHub Actions automatically builds the release APK on push or pull request.
3. You can also run it manually from the repository's **Actions** tab using **Android ARMv7 Build** → **Run workflow**.
4. Download the artifact named `MarkdownSorter-Android8-ARMv7-debug` from the completed workflow run.

The workflow installs Gradle on the GitHub-hosted runner. A local Gradle installation or Gradle wrapper is not required for the GitHub build.

## Local build (optional)

With JDK 17, Android SDK 35, and Gradle 8.9 installed, run:

```bash
gradle --no-daemon assembleRelease
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

## Parser notes

- Chapter boundaries are lines starting exactly with `## `; `#` and `###` headings are not chapter boundaries.
- The duplicate numbered chapter keeps the longest body.
- Unnumbered chapters are sorted alphabetically by title.
- A regex removes only the matching text; it does not automatically remove the surrounding paragraph or line.
- Invalid regex lines are skipped and reported by the app.

## Release build

GitHub Actions builds an optimized **release** APK for `armeabi-v7a` only, with R8 code shrinking/minification and Android resource shrinking enabled. The workflow artifact is **unsigned** because no signing key is included in the source ZIP. To install it on a device, sign the APK with your own release keystore first.
