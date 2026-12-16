# Flow Message

<img src="android/app/src/main/res/mipmap-xxxhdpi/ic_launcher_round.webp" width="72" height="72" alt="Flow Message launcher icon">

Flow Message is a native Android SMS and MMS app built with Kotlin and Jetpack Compose. It appears as **Messaging** on your device.

## Features

- Send and receive SMS and MMS, search messages, and manage conversations with favorites, archives, and blocking.
- Schedule texts, save notes, and set reminders linked to messages.
- Use home-screen widgets, launcher shortcuts, and notification actions to reach conversations and common tasks.
- Customize light and dark themes, wallpapers, glass effects, fonts, and motion. The app supports larger layouts on tablets and foldables.
- Lock conversations and private pages, limit notification previews, and create and restore local backups.

## Install and build

Flow Message supports **Android 8.0 (API 26) and later**. For ordinary messaging, select **Messaging** as the default SMS app during setup. SMS and MMS availability depends on the device, SIM, carrier, and device settings. Carrier charges may apply.

Open [android/](android/) in Android Studio or use the included Gradle wrapper. Install **JDK 25**, Android SDK **Platform 36**, **Build Tools 36.0.0**, and **Platform Tools**. Set `JAVA_HOME` and `ANDROID_HOME` or select the SDK in Android Studio. Java and Kotlin target JVM 17. The first build downloads Gradle and dependencies.

```sh
cd android
./gradlew testDebugUnitTest lintDebug assembleDebug
./gradlew installDebug
```

On Windows, use `.\gradlew.bat` in place of `./gradlew`. The APK is at `android/app/build/outputs/apk/debug/app-debug.apk`. You can install it with `adb install -r <path-to-apk>`. An installed copy must have been signed with the same key for an in-place update. Back up anything you need before replacing an installation.

Run `assembleRelease` to build the optimized release variant. Without local signing credentials, Gradle produces an unsigned APK. See [contributing](CONTRIBUTING.md) for signing and device testing.

### Permissions

| Access | Purpose |
| --- | --- |
| Default SMS role and SMS/MMS access | Read the device inbox and send, receive, and manage carrier messages. |
| Contacts and phone access | Resolve contact names and phone numbers and use available SIM or subscription information. |
| Notifications and vibration | Show incoming messages, reminders, delivery updates, and alert feedback. |
| Exact alarms, restart, foreground service, and wake lock | Support scheduled work, restore scheduling after reboot, and keep supported work running when needed. |
| Location | Share your current location from the composer when requested. |
| Internet | Fetch link previews and support network-backed messaging or attachment operations. |
| Biometrics | Unlock protected areas when biometric authentication is enabled. |
| Legacy storage (Android 9 and earlier) | Write files for supported export and attachment flows on older Android versions. |

### Privacy and limitations

The app reads carrier messages from Android's telephony provider and keeps app settings and related data on the device. Android automatic app backup is disabled. Flow Message can write its own backups and exports to a destination you choose. Treat exported data as private. Link previews can contact external sites, and location is requested when you choose to share it. Conversation locks protect access within the app. SMS and MMS are carrier protocols and do not provide end-to-end encryption.

Notification and scheduling behavior can depend on OS permissions, exact-alarm access, battery controls, and manufacturer settings. Some local font presets use Android's existing font fallback when their optional font files are absent. The public checkout omits the local SF Pro, MiSans, and Dot Matrix font files.

## Contributing and notices

See [contributing](CONTRIBUTING.md) for development and review, [security](SECURITY.md) for private vulnerability reports, and the [changelog](CHANGELOG.md) for version information. The [privacy policy](PRIVACY.md) is also bundled in Settings → About.

GitHub builds can check for updates from Settings → About. Follow the [release guide](docs/RELEASING.md) to generate the signed APK and matching update metadata.

Flow Message has no project license. Third-party components retain their own terms. See [third-party notices](THIRD_PARTY_NOTICES.md).
