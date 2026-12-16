# Flow Message privacy policy

Flow Message is an Android SMS and MMS app. Its core messaging features use Android’s telephony provider and your device’s carrier service.

## Messages, contacts, and app data

- With the default SMS role and the relevant permissions, Flow Message reads the device’s SMS and MMS history, receives incoming messages, and sends messages you compose or schedule. Carriers handle delivery. SMS and MMS do not provide end-to-end encryption.
- When you grant Contacts access, the app uses the device’s address book to resolve senders and help you select recipients. It also uses permitted phone and SIM information to display subscription details and route messages.
- Notes, reminders, scheduled texts, conversation organization, and preferences are stored on the device. Notification content and lock-screen visibility depend on your Android and in-app privacy settings. A conversation lock controls access in Flow Message. Other apps with Android SMS access may still be able to read carrier messages.
- Device location is requested only for the location-sharing action. If you send the resulting message, its recipient receives the shared location.

## Backups, retention, and deletion

Android’s automatic app backup is disabled. Flow Message offers its own exports and backups, including scheduled backups if you enable them. These can contain private data. You choose the destination, which may be a local folder or a provider you select with Android’s document picker. Files at that destination are subject to the provider’s settings and retention.

Stored messages remain in the device’s messaging provider until deleted. Flow Message’s trash and permanent deletion controls apply to supported items as shown in the app. Uninstalling removes the app’s private storage. The device’s SMS provider and backup files you exported are separate and may retain data.

## Network activity

- Link previews can request a linked webpage and its preview media from external websites. Those sites receive ordinary network information such as your IP address and the requested URL. Incoming and outgoing MMS may use your carrier’s data services.
- The GitHub distribution can check the public Flow Message Releases API. This request does not include messages, contacts, conversation contents, or device identifiers. GitHub receives ordinary network information. You can disable automatic checks on the updates screen. APK downloads and installation start only from your explicit actions.
- Sharing the app or opening the repository, issue forms, or release pages hands your chosen action to Android or your browser. The app does not automatically attach logs or your conversations. Long-pressing the version label copies only the diagnostics shown in that action to your clipboard.

Flow Message includes AndroidX, networking and media libraries, and Google Play services location support. The app does not add advertising, analytics, or telemetry SDKs. See the About screen’s third-party notices for credits and component information.
