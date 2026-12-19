<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/assets/branding/hero-dark.webp">
  <img alt="Flow Message, an Android SMS and MMS app, shown with its inbox and a conversation" src="docs/assets/branding/hero-light.webp" width="100%">
</picture>

<h1 align="center">Flow Message</h1>

<p align="center">
  SMS and MMS for Android. Organize your inbox, translate messages, and listen to texts offline.
</p>

<p align="center">
  <a href="https://github.com/omarerad/Flow-Message/releases/latest"><img alt="Download the APK from GitHub Releases" src="https://img.shields.io/badge/Download_the_APK-2563EB?style=for-the-badge&amp;logo=github&amp;logoColor=white"></a>
</p>

<p align="center">
  <a href="#whats-new-in-140">What’s new</a>
  · <a href="#screenshots">Screenshots</a>
  · <a href="#features">Features</a>
  · <a href="#privacy-and-permissions">Privacy</a>
  · <a href="#build-from-source">Build from source</a>
</p>

<p align="center">
  <a href="https://github.com/omarerad/Flow-Message/releases/latest"><img alt="Latest stable release" src="https://img.shields.io/github/v/release/omarerad/Flow-Message?label=stable&amp;color=2563eb&amp;style=flat-square"></a>
  <a href="#download-and-install"><img alt="Android 8.0 and later" src="https://img.shields.io/badge/Android-8.0%2B-2563eb?style=flat-square"></a>
  <a href="#tech-stack"><img alt="Kotlin and Jetpack Compose" src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-2563eb?style=flat-square"></a>
</p>

## What's new in 1.4.0

- **Find messages by day.** Chats now show a heading for each date and the time on each bubble. Turn off date grouping in **Settings → General** to restore full timestamps.
- **Listen offline.** [Read Aloud](#read-aloud) adds 41 voice presets across 16 downloadable packs in eight languages, including Persian and Russian.
- **Use ten more interface languages.** Choose Turkish, Russian, German, Italian, Polish, Vietnamese, Ukrainian, Thai, Dutch, or Romanian. [See all 24 language options](#languages).
- **Restored fonts and smoother animations.** Choose SF Pro, MiSans, or DotMatrix in the GitHub APKs. A smoother transition connects the inbox and each conversation.

[Download and install](#download-and-install) · [Full changelog](CHANGELOG.md)

## Screenshots

<p align="center">
  <a href="docs/assets/screenshots/gallery.webp"><img src="docs/assets/screenshots/gallery.webp" alt="Flow Message home screen and chat on a standard Android phone alongside the dual-pane inbox and chat on an unfolded phone" width="100%"></a>
  <br>The phone shows the inbox and chat separately. The foldable shows both side by side.
</p>

Expand a section to see the app in use. Select any screenshot to open it at full size.

<details>
<summary><strong>Inbox, chat, and filters</strong></summary>

Search conversations from the home screen, open a thread to read or reply, and choose which filters appear as inbox tabs.

<p>
  <a href="docs/assets/screenshots/inbox/home.png"><img src="docs/assets/screenshots/inbox/home.png" alt="Home screen" width="180"></a>
  <a href="docs/assets/screenshots/inbox/chat.png"><img src="docs/assets/screenshots/inbox/chat.png" alt="Chat screen" width="180"></a>
  <a href="docs/assets/screenshots/inbox/filter-tabs.png"><img src="docs/assets/screenshots/inbox/filter-tabs.png" alt="Filter tabs" width="180"></a>
</p>

</details>

<details>
<summary><strong>Notes, reminders, and scheduled messages</strong></summary>

Save notes, set reminders to follow up on messages, and review texts queued to send later.

<p>
  <a href="docs/assets/screenshots/planning/notes.png"><img src="docs/assets/screenshots/planning/notes.png" alt="Notes" width="180"></a>
  <a href="docs/assets/screenshots/planning/message-reminders.png"><img src="docs/assets/screenshots/planning/message-reminders.png" alt="Message reminders" width="180"></a>
  <a href="docs/assets/screenshots/planning/scheduled-messages.png"><img src="docs/assets/screenshots/planning/scheduled-messages.png" alt="Scheduled messages" width="180"></a>
</p>

</details>

<details>
<summary><strong>Archive and Trash</strong></summary>

Move threads out of the main inbox with Archive, or open Trash to review and restore recently deleted items.

<p>
  <a href="docs/assets/screenshots/organization/archive.png"><img src="docs/assets/screenshots/organization/archive.png" alt="Archived conversations" width="180"></a>
  <a href="docs/assets/screenshots/organization/trash.png"><img src="docs/assets/screenshots/organization/trash.png" alt="Trash" width="180"></a>
</p>

</details>

<details>
<summary><strong>App styles and theme picker</strong></summary>

Choose from five app styles and four theme tabs. The Light tab shows all four Light themes. The Dark tab has four themes of its own.

<p>
  <a href="docs/assets/screenshots/appearance/app-styles.png"><img src="docs/assets/screenshots/appearance/app-styles.png" alt="App style picker" width="180"></a>
  <a href="docs/assets/screenshots/appearance/light-theme-picker.png"><img src="docs/assets/screenshots/appearance/light-theme-picker.png" alt="Light theme picker" width="180"></a>
  <a href="docs/assets/screenshots/appearance/retro-theme-picker.png"><img src="docs/assets/screenshots/appearance/retro-theme-picker.png" alt="Retro theme picker" width="180"></a>
</p>

</details>

<details>
<summary><strong>Blur and Frosted glass styles</strong></summary>

Two of the five app styles are shown here. Blur lets the wallpaper show through translucent surfaces. Frosted glass softens the same wallpaper for a matte finish.

<p>
  <a href="docs/assets/screenshots/appearance/blur-home.png"><img src="docs/assets/screenshots/appearance/blur-home.png" alt="Blur home screen" width="180"></a>
  <a href="docs/assets/screenshots/appearance/blur-chat.png"><img src="docs/assets/screenshots/appearance/blur-chat.png" alt="Blur chat" width="180"></a>
</p>

<p>
  <a href="docs/assets/screenshots/appearance/frosted-glass-home.png"><img src="docs/assets/screenshots/appearance/frosted-glass-home.png" alt="Frosted glass home screen" width="180"></a>
  <a href="docs/assets/screenshots/appearance/frosted-glass-chat.png"><img src="docs/assets/screenshots/appearance/frosted-glass-chat.png" alt="Frosted glass chat" width="180"></a>
</p>

</details>

<details>
<summary><strong>Monochrome style</strong></summary>

Both light and dark variants of Monochrome are shown on the home and chat screens, with grayscale surfaces, bubbles, and avatars.

<p>
  <a href="docs/assets/screenshots/appearance/monochrome-light-home.png"><img src="docs/assets/screenshots/appearance/monochrome-light-home.png" alt="Light Monochrome home screen" width="180"></a>
  <a href="docs/assets/screenshots/appearance/monochrome-light-chat.png"><img src="docs/assets/screenshots/appearance/monochrome-light-chat.png" alt="Light Monochrome chat" width="180"></a>
</p>

<p>
  <a href="docs/assets/screenshots/appearance/monochrome-dark-home.png"><img src="docs/assets/screenshots/appearance/monochrome-dark-home.png" alt="Dark Monochrome home screen" width="180"></a>
  <a href="docs/assets/screenshots/appearance/monochrome-dark-chat.png"><img src="docs/assets/screenshots/appearance/monochrome-dark-chat.png" alt="Dark Monochrome chat" width="180"></a>
</p>

</details>

<details>
<summary><strong>Retro themes · 2 of 16 shown</strong></summary>

Coral paper uses warm paper tones and coral accents. Crimson terminal pairs deep red with aged amber. Both use terminal-inspired typography and pixel icons.

<p>
  <a href="docs/assets/screenshots/retro/coral-paper-home.png"><img src="docs/assets/screenshots/retro/coral-paper-home.png" alt="Coral paper home screen" width="180"></a>
  <a href="docs/assets/screenshots/retro/crimson-terminal-home.png"><img src="docs/assets/screenshots/retro/crimson-terminal-home.png" alt="Crimson terminal home screen" width="180"></a>
  <a href="docs/assets/screenshots/retro/crimson-terminal-chat.png"><img src="docs/assets/screenshots/retro/crimson-terminal-chat.png" alt="Crimson terminal chat" width="180"></a>
</p>

</details>

<details>
<summary><strong>Collection themes · 2 of 26 shown</strong></summary>

Black cherry pairs a dark plum background with rose accents. Cobalt punch pairs deep blue with bright coral. Each palette is shown on the home and chat screens.

<p>
  <a href="docs/assets/screenshots/collections/black-cherry-home.png"><img src="docs/assets/screenshots/collections/black-cherry-home.png" alt="Black cherry home screen" width="180"></a>
  <a href="docs/assets/screenshots/collections/black-cherry-chat.png"><img src="docs/assets/screenshots/collections/black-cherry-chat.png" alt="Black cherry chat" width="180"></a>
</p>

<p>
  <a href="docs/assets/screenshots/collections/cobalt-punch-home.png"><img src="docs/assets/screenshots/collections/cobalt-punch-home.png" alt="Cobalt punch home screen" width="180"></a>
  <a href="docs/assets/screenshots/collections/cobalt-punch-chat.png"><img src="docs/assets/screenshots/collections/cobalt-punch-chat.png" alt="Cobalt punch chat" width="180"></a>
</p>

</details>

<details>
<summary><strong>Theme editor, chat bubbles, and home layout</strong></summary>

Build or import a palette and preview it on the home and chat screens. Adjust bubble colors and opacity, or switch the conversation list between Regular and Expanded layouts.

<p>
  <a href="docs/assets/screenshots/appearance/theme-editor.png"><img src="docs/assets/screenshots/appearance/theme-editor.png" alt="Theme Editor with live preview" width="180"></a>
  <a href="docs/assets/screenshots/appearance/chat-bubble-style.png"><img src="docs/assets/screenshots/appearance/chat-bubble-style.png" alt="Chat bubble style editor" width="180"></a>
  <a href="docs/assets/screenshots/appearance/home-screen-layout.png"><img src="docs/assets/screenshots/appearance/home-screen-layout.png" alt="Home screen layout picker" width="180"></a>
</p>

</details>

<details>
<summary><strong>Settings, sound, display, and avatars</strong></summary>

Open Settings to find app preferences, choose notification sounds and haptics, and adjust how dates, message previews, and contact avatars appear.

<p>
  <a href="docs/assets/screenshots/settings/settings.png"><img src="docs/assets/screenshots/settings/settings.png" alt="Settings overview" width="180"></a>
  <a href="docs/assets/screenshots/settings/sound-and-vibration.png"><img src="docs/assets/screenshots/settings/sound-and-vibration.png" alt="Sound and vibration settings" width="180"></a>
  <a href="docs/assets/screenshots/settings/display.png"><img src="docs/assets/screenshots/settings/display.png" alt="Display settings" width="180"></a>
  <a href="docs/assets/screenshots/settings/avatar-styles.png"><img src="docs/assets/screenshots/settings/avatar-styles.png" alt="Contact avatar style picker" width="180"></a>
</p>

</details>

<details>
<summary><strong>Swipe gestures and widgets</strong></summary>

Assign conversation actions to left and right swipes or swipe between tabs. Browse Android home screen widgets and preview styles before adding one.

<p>
  <a href="docs/assets/screenshots/settings/swipe-gestures.png"><img src="docs/assets/screenshots/settings/swipe-gestures.png" alt="Swipe gestures settings" width="180"></a>
  <a href="docs/assets/screenshots/settings/swipe-action-picker.png"><img src="docs/assets/screenshots/settings/swipe-action-picker.png" alt="Swipe right action picker" width="180"></a>
  <a href="docs/assets/screenshots/settings/widgets.png"><img src="docs/assets/screenshots/settings/widgets.png" alt="Widget gallery" width="180"></a>
  <a href="docs/assets/screenshots/settings/widget-styles.png"><img src="docs/assets/screenshots/settings/widget-styles.png" alt="Unread messages widget style preview" width="180"></a>
</p>

</details>

<details>
<summary><strong>Quick messages, MMS, and delivery</strong></summary>

Save reusable replies and text shortcuts, adjust MMS downloads and group messaging, and manage SMS delivery reports and notification grouping.

<p>
  <a href="docs/assets/screenshots/settings/quick-messages.png"><img src="docs/assets/screenshots/settings/quick-messages.png" alt="Quick messages" width="180"></a>
  <a href="docs/assets/screenshots/settings/mms.png"><img src="docs/assets/screenshots/settings/mms.png" alt="MMS settings" width="180"></a>
  <a href="docs/assets/screenshots/settings/additional.png"><img src="docs/assets/screenshots/settings/additional.png" alt="Additional settings" width="180"></a>
</p>

</details>

<details>
<summary><strong>Privacy, blocking, and spam</strong></summary>

Set up App Lock and Chat Lock, manage blocked senders and exceptions, and decide how blocked SMS alerts appear.

<p>
  <a href="docs/assets/screenshots/settings/privacy.png"><img src="docs/assets/screenshots/settings/privacy.png" alt="Privacy settings" width="180"></a>
  <a href="docs/assets/screenshots/settings/blocked-numbers-and-spam.png"><img src="docs/assets/screenshots/settings/blocked-numbers-and-spam.png" alt="Blocked numbers and spam" width="180"></a>
</p>

</details>

<details>
<summary><strong>Storage, backup formats, and advanced settings</strong></summary>

Check message storage, choose an SMS backup format (XML, CSV, XLSX, or JSON), and manage the default SMS role or temporary files.

<p>
  <a href="docs/assets/screenshots/settings/storage-and-restore.png"><img src="docs/assets/screenshots/settings/storage-and-restore.png" alt="Storage and Restore" width="180"></a>
  <a href="docs/assets/screenshots/settings/backup-format.png"><img src="docs/assets/screenshots/settings/backup-format.png" alt="SMS backup format picker" width="180"></a>
  <a href="docs/assets/screenshots/settings/advanced.png"><img src="docs/assets/screenshots/settings/advanced.png" alt="Advanced settings" width="180"></a>
</p>

</details>

## Features

### Translate messages and drafts

Open **Settings → Translate**, choose a target language, and approve the language pack downloads. Long-press a received message to translate it. To check a draft before sending, open the attachment picker and choose **Translate**.

Translations run on your device using [Google Translate](https://cloud.google.com/translate). Automatic language detection requires Google Play services and a model download on first use. You can choose the source language manually if detection is unavailable. Machine translations can contain errors. [Privacy details](PRIVACY.md)

### Read Aloud

In **Settings → Sound & vibration → Voice source**, keep the Android system voice or choose **Downloaded offline voice**. Open **Manage voice packs** to preview a voice and download its pack. Adjust **Speech speed** and choose when to read incoming messages aloud.

Third-party packs cover Persian, Russian, German, Spanish, Brazilian Portuguese, English, Mandarin Chinese, and Arabic. Voice models download separately from the APK. Once installed, they work offline. [Voice packs and model details](android/VOICES.md)

### Keep the important threads close

Search the inbox or an individual conversation, pin frequent contacts, and archive threads you want to keep out of the main list.

On-device spam detection flags potentially unwanted messages. You can also import blocked numbers from Android’s system block list.

![The inbox and a conversation in Flow Message](docs/assets/features/messaging.webp)

### Choose how messaging feels

Start with Light, Dark, Pure black, or your system setting. Change the palette, wallpaper, type, and chat bubbles, or build a theme in the theme editor. Choose **Blur** for translucent surfaces or **Frosted glass** for a softer finish. Live blur and some glass effects depend on Android version, hardware acceleration, and device blur support.

Under **Settings → Appearance → Typography**, preview bubble text from 10 to 25 sp or reset it to the default of 15 sp.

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

### Home screen widgets

Put your inbox, a favorite conversation, unread counts, or reminders on your Android home screen. Open **Settings → Widgets** to browse the gallery, preview a style, and add a widget. You can also choose a profile card or quick actions for tasks like composing a message. Widget placement depends on your launcher.

![The Flow Message widget gallery and an inbox widget preview](docs/assets/features/widgets.webp)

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

</details>

<details>
<summary><strong>Appearance, display, and motion</strong></summary>

- Choose Solid, Blur, Frosted glass, Monochrome, or Retro surfaces. Import or export custom theme palettes.
- Use Material You wallpaper colors where supported. Change launcher icons and the launcher label.
- Adjust chat bubble shapes, colors, and spacing. Choose a bundled font or import a local font.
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

**Android 8.0 or later (API 26).** Get the [latest signed APK](https://github.com/omarerad/Flow-Message/releases/latest) or choose a [version 1.4.0](https://github.com/omarerad/Flow-Message/releases/tag/v1.4.0) download below.

| APK | Choose this for | Download size |
| --- | --- | ---: |
| [ARM64](https://github.com/omarerad/Flow-Message/releases/download/v1.4.0/Flow-Message-v1.4.0-arm64-v8a.apk) | Most current Android phones | 28.44 MB |
| [ARMv7](https://github.com/omarerad/Flow-Message/releases/download/v1.4.0/Flow-Message-v1.4.0-armeabi-v7a.apk) | Older 32-bit ARM devices | 27.13 MB |
| [Universal](https://github.com/omarerad/Flow-Message/releases/download/v1.4.0/Flow-Message-v1.4.0-universal.apk) | x86 devices and emulators, or if you’re unsure | 77.11 MB |

1. Download one APK. All three include the same features, fonts, and interface languages.
2. Open the APK on Android. If prompted, allow your browser or file manager to install it.
3. Open **Messaging**, choose it as your default SMS app, and grant the permissions for the features you want to use.

SMS and MMS depend on the device, SIM, carrier, and settings. Standard carrier charges can apply. Android’s notification, exact-alarm, and battery controls can affect alerts and scheduled work.

For future updates, open **Settings → About → Check for updates**. The GitHub build selects a compatible APK and shows its filename and size before you confirm. In-place updates require a compatible signing certificate. Debug builds use a separate development key.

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
| Internet and APK installation | Fetch optional link previews, translation models, voice packs, and GitHub updates. The GitHub build can open the Android installer when you choose to install an update. MMS may use carrier data. |

Link preview requests reach external sites and can load remote media. Update checks reach GitHub. SMS and MMS lack end-to-end encryption, and locks protect access within Flow Message. SMS exports contain readable message data. Your chosen backup destination can be a local folder or a document provider. [Privacy policy](PRIVACY.md) · [Security reporting](SECURITY.md)

## Languages

Choose your language under **Settings → General → App language**, or follow the device language.

- English (US), English (UK), Deutsch, Español, Français, Italiano, Nederlands, Português (Brasil)
- Polski, Română, Русский, Українська, Türkçe, العربية, فارسی
- Bahasa Indonesia, Bahasa Melayu, Filipino, Tiếng Việt, ไทย, 简体中文, 繁體中文, 日本語, 한국어

English (UK) uses regional overrides. Other translations can fall back to English for untranslated strings.

## Tech stack

| Area | Implementation |
| --- | --- |
| App and UI | Kotlin, Jetpack Compose, Material 3, Navigation Compose, AndroidX Window |
| Structure | Compose screens and ViewModels, repository interfaces, Dagger Hilt, coroutines and Flow |
| Storage | Android telephony provider, Room, Preferences DataStore, app-local files |
| Background work | WorkManager for automatic backups and OTP cleanup, AlarmManager and broadcast receivers for scheduled SMS and reminders |
| Translation and speech | Google ML Kit, Android text-to-speech, Sherpa-ONNX, ONNX Runtime |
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

Run `assembleRelease` for an optimized release build. The default release is unsigned unless signing is configured locally. SF Pro, MiSans, and DotMatrix are excluded from Git. Source builds use fallback fonts when those files are absent. See the [signing instructions](CONTRIBUTING.md#build-and-test) and the [optimized APK build guide](docs/OPTIMIZED_RELEASE.md).

## Contributing

Use the [issue templates](.github/ISSUE_TEMPLATE) for bug reports or feature ideas. Include your app version, Android version, reproduction steps, and sanitized evidence. Keep pull requests focused and describe the checks you ran. For translations, follow the [translation glossary](localization/translation_glossary.md) and run the localization validator. [Contributor guide](CONTRIBUTING.md)

## Credits

Designed and developed by AXEON. [GitHub profile](https://github.com/omarerad)

Flow Message uses Hugeicons, Haze, Kyant Backdrop and Shapes, and the bundled Google Sans, JetBrains Mono, Lexend, Plus Jakarta Sans, and Roboto fonts. [Hugeicons](https://hugeicons.com/) · [Haze](https://github.com/chrisbanes/haze) · [Backdrop](https://github.com/Kyant0/AndroidLiquidGlass) · [Shapes](https://github.com/Kyant0/Shapes) · [Third-party notices](THIRD_PARTY_NOTICES.md)

<p align="center">
  <img src="docs/assets/branding/flow-message-logo.png" alt="Flow Message launcher icon" width="44"><br>
  <a href="#flow-message">Back to top</a>
</p>
