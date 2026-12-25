# Markdown Sorter & Cleaner (Android)

Android source project for sorting and cleaning Markdown chapter files. It is configured for **32-bit ARM (`armeabi-v7a`) devices running Android 8.0 (API 26) or newer**.

## Cleaning behavior

The cleaner uses two independent stages:

1. **Built-in domain-ad cleanup** detects domain suffixes such as `.com`, `.net`, `.co`, `.org`, `.info`, `.xyz`, `.site`, `.online`, `.ru`, `.id`, and other common suffixes. If a domain appears on a line after a complete sentence, the sentence through its last `.`, `!`, or `?` is preserved and the trailing advertisement is removed. If there is no preceding sentence, the entire line is removed. This stage does not depend on the imported text rules.
2. **Imported regex rules** are compiled from the selected TXT file, one non-empty line per Java regular expression. Lines beginning with `#` are comments. These rules remove matching text from chapter titles and bodies. This supports the supplied long Ranobes obfuscation regex as well as other custom expressions. Invalid expressions are skipped and their line numbers are reported.

The UI shows the selected Markdown target filenames, the imported rule-list filename, the active rule count, and the imported regex entries. A simple loading indicator and status message are shown during rule import and processing. When processing finishes, the Save As picker opens immediately so saving is part of the same workflow rather than a separate manual step.

## Other features

- Imports multiple Markdown files through Android's document picker.
- Parses chapters beginning with `## `.
- Removes repeated chapter-title blocks at the start of chapter bodies.
- Merges duplicate numbered chapters, keeping the longest body.
- Merges unnumbered duplicates by normalized title and first body line.
- Sorts numbered chapters numerically, followed by unnumbered titles alphabetically.
- Immediately opens Android’s Save As document picker when processing finishes, with a suggested output filename (for one input: `<source>_cleaned.md`; for multiple inputs: `cleaned_markdown.md`). The user can rename the output and choose device storage or another writable document provider.
- The original input files are never overwritten. The Save again button remains available if the first save is cancelled or another copy is needed.
- Exports the imported regex list as a plain TXT file.

## Android compatibility and ABI

- Minimum Android version: **Android 8.0 (API 26)**
- Target SDK: 35
- ABI: **armeabi-v7a only (32-bit ARM)**
- Java/Kotlin target: 17
- Android Gradle Plugin: 8.7.3
- Gradle: 8.9

This APK is not configured for `arm64-v8a`, x86, or x86_64.

## Build on GitHub

The included workflow is `.github/workflows/android.yml`.

1. Push the project to the `main` or `master` branch.
2. GitHub Actions builds the optimized release APK on push or pull request.
3. You can also run it manually from the repository's **Actions** tab using **Android ARMv7 Release** → **Run workflow**.
4. Download the artifact named `MarkdownSorter-Android8-ARMv7-release-unsigned`.

The workflow installs Gradle on the GitHub-hosted runner. A local Gradle installation or Gradle wrapper is not included.

## Local build (optional)

With JDK 17, Android SDK 35, and Gradle 8.9 installed, run:

```bash
gradle --no-daemon clean assembleRelease
```

The APK is written to `app/build/outputs/apk/release/app-release-unsigned.apk` (exact filename may vary by Android Gradle Plugin version).

## Release configuration

The release build enables R8 code shrinking/minification and Android resource shrinking. It targets `armeabi-v7a` only. The workflow artifact is unsigned because no signing key is included; sign it with your own release keystore before installing it as a release APK.
