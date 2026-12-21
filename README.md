# Markdown Sorter & Cleaner (Android)

This is the Android source project, not a prebuilt APK. Open the folder in Android Studio and build the `app` module.

## What it does

1. Imports multiple `.md` files through Android's document picker.
2. Imports the supplied spam-pattern `.txt` file. Each non-empty line is treated as one Java regular expression; `#` comment lines are ignored.
3. Removes every regex match from chapter titles and chapter bodies. This handles the supplied obfuscated Unicode letter-class expression as well as suffix expressions such as `^\s*\.com\s*$` and `^\s*\.net\s*$`.
4. Parses `## ` chapter headings, removes repeated title blocks at the beginning of chapter bodies, deduplicates chapters, and sorts numbered chapters numerically before unnumbered titles.
5. Saves the result as `file.md`.
6. Exports the imported regex list as a plain `.txt` file so it remains importable by other tools.

Original source files are read only and are never overwritten.

## Build

- Android Studio: open this directory, allow Gradle sync, then Build > Build Bundle(s) / APK(s) > Build APK(s).
- Command line (with Android SDK installed): `./gradlew assembleDebug`
- APK output: `app/build/outputs/apk/debug/app-debug.apk`

## Compatibility

- Minimum Android: 6.0 (API 23)
- Compile/target SDK: 35
- Java/Kotlin target: 17

## Notes

The parser follows the supplied C program's `## ` heading convention. It does not treat `#` or `###` headings as chapter boundaries. A regex removes only the text matched by that expression; it does not automatically remove the surrounding paragraph or line.
