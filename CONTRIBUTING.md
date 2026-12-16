# Contributing

Read the [README](README.md) for prerequisites. Open the `android/` directory as the Android Studio project and sync Gradle, or run the bundled wrapper there.

## Build and test

From `android/` run the following commands. On Windows, use `.\gradlew.bat`.

```sh
./gradlew clean testDebugUnitTest lintDebug assembleDebug
./gradlew assembleRelease
./gradlew connectedDebugAndroidTest
```

Run the last command on a disposable emulator with synthetic messages. Some instrumentation tests require the app to be the default SMS handler and can insert or delete test data. The suite includes checks that need pre-seeded conversations or explicit runner arguments. Consult the setup in [the instrumentation tests](android/app/src/androidTest/java/com/flowmessage) before running those checks. When reproducing device-specific behavior, include the API level, form factor, and relevant role and permission state. Use `-PtargetAbi=x86_64` for an x86-64 emulator or `-PtargetAbi=arm64-v8a` for an ARM64 device. Omit the optional ABI filter for the standard APK.

Run `python android/tools/validate_localizations.py` from the repository root when modifying translated resources. The validator has an `--allow-missing` option for checking resource structure when translations still use English fallback. Use the [translation glossary](localization/translation_glossary.md) for established terms. Keep Room schema exports in `android/app/schemas/` with any database changes.

The standard Android debug key works for fresh installs. For an existing development install, the build can use its matching local key at `android/app/debug.keystore`. For a signed release, use the existing release key and set the following properties in your **user-level** Gradle properties file.

- `MYAPP_RELEASE_STORE_FILE` with the absolute local path to the keystore
- `MYAPP_RELEASE_STORE_PASSWORD`
- `MYAPP_RELEASE_KEY_ALIAS`
- `MYAPP_RELEASE_KEY_PASSWORD`

The build also supports `android/app/release.keystore` with `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, and `RELEASE_KEY_PASSWORD` as Gradle properties or environment variables. Keep signing material and values out of issues, pull requests, and Git.

## Report issues and submit changes

Use the bug report or feature request template. For bugs include reproduction steps, expected behavior, the app version, and Android version. Use synthetic conversations and redact screenshots, phone numbers, recipients, message bodies, and backups. Follow [SECURITY.md](SECURITY.md) for vulnerabilities.

Keep pull requests focused. Follow existing Kotlin and Compose conventions, preserve Android version and device compatibility, and describe the checks you ran. For UI changes, attach sanitized evidence and include relevant appearance, accessibility, or screen-size checks.
