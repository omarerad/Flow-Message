<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/assets/branding/hero-dark.webp">
  <img alt="Flow Message, an Android SMS and MMS app, shown with its inbox and a conversation" src="docs/assets/branding/hero-light.webp" width="100%">
</picture>

# Flow Message

<p align="center"><strong>Make your inbox yours.</strong></p>

<p align="center">
  SMS and MMS for Android, with a customizable inbox, saved replies, and local SMS backups.
</p>

<p align="center">
  <a href="https://github.com/omarerad/Flow-Message/releases/latest"><img alt="Download the APK from GitHub Releases" src="https://img.shields.io/badge/Download_the_APK-2563EB?style=for-the-badge&amp;logo=github&amp;logoColor=white"></a>
</p>

<p align="center">
  <a href="#screenshots">Screenshots</a>
  · <a href="#features">Features</a>
  · <a href="#privacy-and-permissions">Privacy</a>
  · <a href="#build-from-source">Build from source</a>
</p>

<p align="center">
  <a href="https://github.com/omarerad/Flow-Message/releases/tag/v1.0.0"><img alt="Stable release 1.0.0" src="https://img.shields.io/badge/stable-1.0.0-2563eb?style=flat-square"></a>
  <a href="#download-and-install"><img alt="Android 8.0 and later" src="https://img.shields.io/badge/Android-8.0%2B-2563eb?style=flat-square"></a>
  <a href="#tech-stack"><img alt="Kotlin and Jetpack Compose" src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-2563eb?style=flat-square"></a>
</p>

Flow Message brings everyday carrier messaging into an inbox you can arrange around the conversations you care about. It appears as **Messaging** by default on your device. Set it as your default SMS app to use your existing message history and start messaging with your device’s SIM and carrier.

## Screenshots

Select any screenshot to open it at full resolution. The conversations shown use fictional data.

<table align="center">
  <tr>
    <td align="center" valign="top" width="50%">
      <a href="docs/assets/screenshots/inbox.png"><img src="docs/assets/screenshots/inbox.png" alt="The Flow Message inbox in a standard Android phone layout" width="245"></a>
      <br><strong>Phone · Home screen</strong>
      <br>Find and filter conversations.
    </td>
    <td align="center" valign="top" width="50%">
      <a href="docs/assets/screenshots/conversation.png"><img src="docs/assets/screenshots/conversation.png" alt="An open SMS conversation and composer in a standard Android phone layout" width="245"></a>
      <br><strong>Phone · Chat</strong>
      <br>Read messages and use saved replies.
    </td>
  </tr>
</table>

<p align="center">
  <a href="docs/assets/screenshots/foldable.png"><img src="docs/assets/screenshots/foldable.png" alt="Flow Message on an unfolded Android phone, with the inbox on the left and an open chat on the right" width="740"></a>
  <br><strong>Foldable Android phone · Inner display</strong>
  <br>Browse the inbox and read the selected conversation side by side.
</p>

## Features

### Keep the important threads close

Search the inbox or an individual conversation, pin frequent contacts, and archive threads you want to keep out of the main list.

![The inbox and a conversation in Flow Message](docs/assets/features/messaging.webp)

### Choose how messaging feels

Start with Light, Dark, Pure black, or your system setting. Change the palette, wallpaper, type, and chat bubbles, or build a theme in the theme editor. Choose **Blur** for translucent surfaces or **Frosted glass** for a softer finish. Live blur and some glass effects depend on Android version, hardware acceleration, and device blur support.

![Flow Message’s dark inbox next to its Appearance settings](docs/assets/features/appearance.webp)

### Put frequently used replies within reach

Save phrases in Quick Messages, add them to the swipeable composer bar, or give them a shortcut that expands after you type a space. Open the attachment panel to add media, share contact information, or share your location on request.

![Quick Messages settings and the attachment panel in Flow Message](docs/assets/features/productivity.webp)

### Control what others can see

Use a PIN for App Lock, Chat Lock, and selected private pages. Compatible enrolled biometrics can also be enabled.

![Privacy settings and Storage and Restore in Flow Message](docs/assets/features/privacy-and-backup.webp)

### Notes

Jot down a plan or use **Add to note** on a message to save a detail from a conversation. Open **Notes & Reminders** from the inbox menu to create, find, or edit your notes. Notes stay on your device.

![The Notes list and editor with a fictional weekend bookshop plan](docs/assets/features/notes.webp)

### Scheduled messages

Write an SMS now and choose when it should go out. Touch and hold **Send** in a conversation to open the scheduler. Use **Scheduled messages** from the inbox menu to review status, edit the text, reschedule, or cancel a pending SMS. Android’s alarm and battery settings can affect delivery timing.

![The SMS scheduler and its date picker in a conversation with a fictional contact](docs/assets/features/scheduled-messages.webp)

### Message reminders

Touch and hold a message and choose **Add reminder** to set a one-time or repeating alert for yourself. Manage reminders in **Notes & Reminders**, then jump back to the original message when you’re ready to follow up.

![Reminder options for a selected message in Flow Message](docs/assets/features/message-reminders.webp)

### Backup & restore

In **Settings → Storage & Restore**, save or share an SMS backup, choose a destination, or set up automatic XML backups. Restore from XML, CSV, XLSX, or JSON, preview the SMS records before importing, and decide how duplicates should be handled. Exports contain readable SMS data. MMS and attachments are outside the backup format.

![The SMS backup format picker and restore preview, including duplicate-handling options](docs/assets/features/backup-and-restore.webp)

### More features

<details>
<summary><strong>Messaging and inbox</strong></summary>

- Send and receive carrier SMS and MMS, including group MMS where supported. Choose a SIM on compatible multi-SIM devices.
- Send long SMS in multiple parts, inspect timestamps and message details, enable supported delivery reports, and retry failed sends.
- Save drafts, select multiple messages, copy or forward messages, and star messages for later.
- Filter by date, customize inbox tabs, swipe to perform an action, and manage multiple conversations at once.
- Mark threads read or unread, mute conversations, manage blocked senders and exceptions, and recover supported deleted items from Trash or delete them permanently.

</details>

<details>
<summary><strong>Composer and shortcuts</strong></summary>

- Pick photos, videos, audio, and supported files for MMS within carrier limits. Share a contact as text or as a contact file.
- Detect and copy supported verification codes, optionally clean up older OTP messages, and use links and optional link previews.
- Add an SMS signature.
- Edit your personal card and choose which fields to copy, share as text, export as a vCard, or share by QR code. Use **Share my info** from the composer.
- Browse and configure home-screen widgets for messages, favorites, reminders, your profile, and common actions. Launcher support varies.

</details>

<details>
<summary><strong>Appearance, display, and motion</strong></summary>

- Choose Solid, Blur, Frosted glass, Monochrome, or Retro surfaces. Import or export custom theme palettes.
- Use Material You wallpaper colors where supported. Change launcher icons and the launcher label.
- Adjust chat bubble shapes, colors, and spacing, and choose fonts or import a local font. Some presets use fallback fonts when their optional font files are absent from the checkout.
- Choose date and time formats, contact photos or generated avatars, and display sizing. Reduce or remove animations and use a static banner.
- Use adaptive panes for messaging, settings, and notes on sufficiently wide windows, including tablets and foldables.

</details>

<details>
<summary><strong>Privacy, notifications, and feedback</strong></summary>

- Set an automatic lock delay, lock when the screen turns off, manage locked chats, and protect Notes and Reminders.
- Control notification previews and lock-screen visibility, and enable screenshot or recent-app preview protection. Recent-app preview protection uses an Android 13+ API.
- Use incoming-message notification channels and their available actions, control notification grouping, and set up sound, vibration, or read-aloud feedback.
- Choose **System Default**, **Soft Touch**, **Dynamic Pulse**, or **Custom** haptics, with previews and per-action controls in Custom. Available effects depend on the device’s vibration hardware.

</details>

<details>
<summary><strong>Storage and restore</strong></summary>

- Check device storage, SMS and conversation totals, import details, and backup history.
- Save or share SMS exports in XML, CSV, XLSX, or JSON. Filter by message direction, conversations, or date.
- Preview an import and choose **Skip duplicates**, **Replace duplicates**, or **Import all**.
- Choose a backup folder and schedule automatic XML backups daily, weekly, monthly, or on app launch. Privacy protections can pause automatic backups.
- Backups cover SMS. MMS and its attachments are outside this backup format.

</details>

## Download and install

**Android 8.0 or later (API 26).** Get the signed APK from [GitHub Releases](https://github.com/omarerad/Flow-Message/releases/latest). The current stable release is [v1.0.0](https://github.com/omarerad/Flow-Message/releases/tag/v1.0.0), version code `6`.

1. Download the **ARM64** APK for most current phones, **ARMv7** for compatible older 32-bit devices, or **universal** if you are unsure or using an x86 emulator.
2. Open the APK on Android. If prompted, allow your browser or file manager to install it.
3. Open **Messaging**, choose it as your default SMS app, and grant the permissions for the features you want to use.

SMS and MMS depend on the device, SIM, carrier, and settings. Standard carrier charges can apply. Android’s notification, exact-alarm, and battery controls can affect alerts and scheduled work.

Install v1.0.0 directly from GitHub Releases. In-app checks under **Settings → About → Check for updates** require release metadata that v1.0.0 is currently missing. An in-place update requires compatible signing certificates. Debug builds use a development signing key. [Changelog](CHANGELOG.md) · [Release guide](docs/RELEASING.md)

## Privacy and permissions

Flow Message uses Android’s telephony provider for SMS and MMS. Preferences, notes, reminders, and other app data are stored on the device. The app requires no account and declares no advertising, analytics, or crash-reporting SDKs in its app dependencies. Android automatic app backup is disabled.

| Access | Purpose |
| --- | --- |
| Default SMS role and SMS/MMS permissions | Read and manage the device inbox and send or receive carrier messages. |
| Contacts, phone state, and phone numbers | Resolve contacts and show or select available SIMs. |
| Notifications and vibration | Alert you to incoming messages, delivery updates, and reminders. Android 13+ prompts for notification permission. |
| Exact alarms, boot, foreground service, and wake lock | Support scheduled texts and reminders, including rescheduling after reboot. |
| Approximate or precise location | Share your location when you request it in the composer. |
| Biometrics | Unlock protected areas on compatible devices when enabled. |
| Storage and the Android file picker | Save, share, or restore files you choose. Legacy storage access applies through Android 9. |
| Internet and APK installation | Fetch optional link previews and GitHub release metadata. The GitHub build can open the Android installer when you choose to install an update. MMS may use carrier data. |

Link preview requests reach external sites and can load remote media. Update checks reach GitHub. SMS and MMS lack end-to-end encryption, and locks protect access within Flow Message. SMS exports contain readable message data. Your chosen backup destination can be a local folder or a document provider. [Privacy policy](PRIVACY.md) · [Security reporting](SECURITY.md)

## Languages

Choose your language under **Settings → General → App language**, or follow the device language.

- English (US), English (UK)
- Español, Français, Português (Brasil)
- 简体中文, 繁體中文, 日本語, 한국어

English (UK) uses regional overrides. Other translations can fall back to English for untranslated strings.

## Tech stack

| Area | Implementation |
| --- | --- |
| App and UI | Kotlin, Jetpack Compose, Material 3, Navigation Compose, AndroidX Window |
| Structure | Compose screens and ViewModels, repository interfaces, Dagger Hilt, coroutines and Flow |
| Storage | Android telephony provider, Room, Preferences DataStore, app-local files |
| Background work | WorkManager for automatic backups and OTP cleanup, AlarmManager and broadcast receivers for scheduled SMS and reminders |
| Media and effects | Coil, OkHttp, jsoup, Haze, Kyant Backdrop and Shapes, Swipe, ZXing, Hugeicons |
| Build | Gradle 9.4.1, Android Gradle Plugin 9.0.1, KSP, R8 for release optimization |

The application ID is `com.axeon.flowmessage` and the Kotlin namespace is `com.flowmessage`. The app targets and compiles against API 36. Java and Kotlin output target JVM 17.

## Build from source

Install **JDK 25** to match CI, Android SDK **Platform 36**, **Build Tools 36.0.0**, and **Platform Tools**. Use a version of Android Studio that supports [Android Gradle Plugin 9.0](https://developer.android.com/studio/releases#android_gradle_plugin_and_android_studio_compatibility) and open the `android/` directory. For the command line, point `JAVA_HOME` and `ANDROID_HOME` to your installations, or configure the SDK in Android Studio.

```sh
git clone https://github.com/omarerad/Flow-Message.git
cd Flow-Message/android
./gradlew testDebugUnitTest lintDebug assembleDebug
```

On Windows, run `.\gradlew.bat testDebugUnitTest lintDebug assembleDebug` from `Flow-Message/android`. The debug APK is written to `android/app/build/outputs/apk/debug/app-debug.apk`. With an emulator or test device connected, run `./gradlew installDebug` or `.\gradlew.bat installDebug`. For an x86-64 emulator, you can pass `-PtargetAbi=x86_64` to Gradle.

Run `assembleRelease` for an optimized release build. The default release is unsigned unless signing is configured locally. See the [signing instructions](CONTRIBUTING.md#build-and-test) and the [release guide](docs/RELEASING.md).

## Contributing

Use the [issue templates](.github/ISSUE_TEMPLATE) for bug reports or feature ideas. Include your app version, Android version, reproduction steps, and sanitized evidence. Keep pull requests focused and describe the checks you ran. For translations, follow the [translation glossary](localization/translation_glossary.md) and run the localization validator. [Contributor guide](CONTRIBUTING.md)

## Credits

Designed and developed by AXEON. [GitHub profile](https://github.com/omarerad)

Flow Message uses Hugeicons, Haze, Kyant Backdrop and Shapes, and the bundled Google Sans, JetBrains Mono, Lexend, Plus Jakarta Sans, and Roboto fonts. [Hugeicons](https://hugeicons.com/) · [Haze](https://github.com/chrisbanes/haze) · [Backdrop](https://github.com/Kyant0/AndroidLiquidGlass) · [Shapes](https://github.com/Kyant0/Shapes) · [Third-party notices](THIRD_PARTY_NOTICES.md)

<p align="center">
  <img src="docs/assets/branding/flow-message-logo.png" alt="Flow Message launcher icon" width="44"><br>
  <a href="#flow-message">Back to top</a>
</p>
