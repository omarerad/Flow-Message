# Flow Message MMS audit

## What “Sending” tells us

The previous implementation returned a sending message after dispatch and could leave the provider row in the outbox indefinitely. A missing callback, loss of the SMS role, a provider update returning zero rows, or a stale cache could all produce that symptom. There was a receiver, but no deadline. The original device's callback, carrier APN and radio trace are unavailable. No evidence identifies a particular carrier or Android service failure on that device.

The emulator reported MMS disabled in its carrier bundle. That stopped five initial send tests **before** dispatch. Debug instrumentation now supplies lab capabilities. Release still checks the device, SMS role, subscription, carrier MMS setting, group policy, recipient count and total encoded size. A disabled carrier setting produces a preflight error. It does not explain a confirmed dispatch followed by silence.

## Verification on 20 December 2026

Windows, Messaging_Notifications_API_37, emulator-5554, x86_64, debug package com.axeon.flowmessage. The physical phone was untouched.

| Check | Observed result |
| --- | --- |
| Gradle test | 166 passed, zero failures, errors or skips. Includes subscription selection, wire bytes, malformed lengths, result handling and SMS regression tests. No separate testReleaseUnitTest task exists. |
| Python validator | 3 passed, including five field corruptions and truncated and trailing data. |
| Windows test-mms.ps1 | Installed debug and test APKs. All seven MMS tests passed in 9.826 seconds. Confirmed ADB reverse cleanup. |
| mediaAndGroup | Individual PNG, MP3 and MP4 sends succeeded. Two recipients, text and all three attachments passed wire checks, provider and cache byte comparisons, subject and group assertions. |
| subjectOnly | UTF-8 subject with no user parts accepted. |
| failures | MMSC rejection, truncated confirmation, wrong transaction, HTTP 413, disconnected socket and read timeout all reached failed provider state with specific reasons. |
| oversize | An MP3 exceeding a 1 KiB application limit was rejected locally. |
| boundedRetry | One explicit retry followed by acceptance reached sent. Repeated retry reached failed. |
| missingCallbackAndLateSuccess | A suppressed callback triggered the actual WorkManager deadline, shortened to two seconds in the lab. Late success was ignored and the file removed. |
| incomingRetryAndDuplicate | Invalid retrieval failed, manual retry succeeded, duplicate push produced one row, persisted subject, body and image length matched, and the notification showed the retrieved text. |
| Chat inspection | ARTEMIS hierarchy showed the subject, image node, body and original date. No pixel, playback or physical modem verification. Autonomous ARTEMIS lacked a provider key. |
| Release isolation | Release Kotlin compilation and manifest merge passed. Inspected the compiled release transport with javap and checked the manifest for debug networking. No signed release APK built or installed. |

The stricter notification check initially failed even though the database was correct. NotificationService logged that the update was too old. The fixture retains its December 2025 date. The app now uses the current time when posting the alert. The same fixture passed the notification content assertion and chat inspection.

### Broader instrumentation

The broad run used the earlier six-case MMS suite. AndroidJUnitRunner logged 58 tests and three failures before a UiAutomation disconnect exception during teardown. Console output had 41 pass markers. The other 14 had neither a pass marker nor a failure, including assumption-controlled fixtures. Do not count those as verified. Optional archive, voice, permission and data checks depend on separate fixtures.

- Both FinalValidationTest checks passed after the SMS benchmark populated the missing 5,000-message thread. The existing benchmark seeded the emulator up to 20,000 SMS, then a 5,000-message thread, and attempted to seed sample contacts. Benchmark records remain on this emulator.
- WallpaperRestartTest encountered an already registered automation service. It passed after releasing the emulator UI automation session.
- PrivacyNotificationTest requires a pre-locked synthetic chat and fixtureThread argument. It failed before the notification assertion.
- ReplyEvidenceTest initially skipped its UI assertion due to the automation conflict. After release, the LIGHT/SOLID disabled composer node was missing in both grouped and isolated runs. The other two reply tests passed. The failure remains unresolved. No reply UI was modified.

## Reproduce on Windows

Use an isolated x86_64 emulator with Flow Message debug installed, selected as default SMS handler, notifications enabled and automatic MMS retrieval on. It needs an emulated subscription. Keep the test conversation unmuted and unlocked. Use Python 3.10+, PowerShell 7, the project JDK, Android SDK and adb on PATH. From the repository root, substitute the emulator serial reported by adb.

```powershell
adb devices -l
pwsh -NoProfile -File .\tools\test-mms.ps1 -Serial emulator-5554
```

The script builds and installs both debug APKs, runs the JVM and Python tests, starts the loopback-only server, reverses TCP 8765, runs the MMS class, then removes that reverse mapping and stops its server. The class is opt-in. Its scenarios affect the debug process while active. Use synthetic data only, with no other traffic. It creates and removes actual provider rows. Do not use the general instrumentation suite for routine MMS testing. Its separate scale benchmarks populate thousands of SMS records.

To inspect the chat during a manual run, start `python -B tools/mock_mmsc.py` and use the following after installing the debug and test APKs. Stop the server afterwards. The optional 45-second inspection interval starts once the chat becomes active.

```powershell
adb -s emulator-5554 reverse tcp:8765 tcp:8765
adb -s emulator-5554 shell am instrument -w -e mmsLab true -e inspectChat true -e class 'com.flowmessage.system.MmsLabTest#incomingRetryAndDuplicate' com.axeon.flowmessage.test/androidx.test.runner.AndroidJUnitRunner
adb -s emulator-5554 reverse --remove tcp:8765
```

## Production pipeline and findings

- **Routing.** The composer and chat call TelephonySmsRepositoryImpl. Explicit active subscription IDs take precedence. Otherwise use the one-based selected slot, default SMS subscription or sole active subscription as applicable. Ambiguous or inactive choices fail. The [SmsManager reference](https://developer.android.com/reference/android/telephony/SmsManager) explains the multi-SIM risk of relying on the default manager. API 31+ uses createForSubscriptionId. Earlier versions use getSmsManagerForSubscriptionId. SMS dispatch is unchanged.
- **Wire format.** MmsSender stages the MMS 1.2 Send.req with a transaction, insert-address token, typed telephone recipients, plain email addresses, UTF-8 subject and related multipart content. The SMIL root points at unique sanitized content locations. Content IDs use WSP quoted strings as in [AOSP PduComposer](https://android.googlesource.com/platform/packages/apps/Messaging/+/master/src/com/android/messaging/mmslib/pdu/PduComposer.java). Encoded strings support the high-bit quote prefix. Overlong lengths, truncated parts and invalid retrieve results fail decoding. A subject-only request carries a SMIL root with an empty body. Acceptance by individual MMSCs remains untested.
- **Permissions and dispatch.** The manifest requests SEND_SMS, RECEIVE_MMS and READ_PHONE_STATE. The MMS WAP receiver requires BROADCAST_WAP_PUSH from the sender. The transfer receiver is private. A non-exported FileProvider permits temporary grants. The [AOSP MMS broker](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/android14-security-release/services/core/java/com/android/server/MmsServiceBroker.java) grants the service and carrier handler URI access. Removed the hardcoded service package grant. The debug client opens the actual content URIs as the app. This verifies the paths and stream modes, but cannot prove an OEM service can open them across UIDs.
- **Results.** Explicit, one-shot, mutable PendingIntents use a unique URI per attempt. [AOSP SendRequest](https://android.googlesource.com/platform/packages/services/Mms/+/refs/heads/main/src/com/android/mms/service/SendRequest.java) carries response bytes in EXTRA_MMS_DATA. An OK result without bytes is accepted for carrier-service compatibility. Supplied confirmations must match message type, version, transaction, success status and message ID. HTTP errors, malformed data and rejection are distinct. The app ignores untrusted server response text. Result mapping covers cancellation, unspecified, invalid APN, connection, HTTP, I/O, retry, configuration, no network, invalid or inactive subscription, data disabled and carrier disabled. The passive-device constant is looked up when available. Unknown codes retain the numeric value.
- **Recovery.** WorkManager persists a five-minute deadline. Android can defer it during sleep or force-stop. Attempt matching suppresses stale callbacks. Only an explicit MMS_ERROR_RETRY triggers one further send using the same transaction, provider row and subscription. A timeout is an unknown delivery outcome. Check before manually resending. Older locally tracked outbox entries appear failed after ten minutes on reload. Status writes check the provider count and use a local fallback if writing fails. A failed provider write can still leave other SMS apps showing an outbox row.
- **Incoming.** [WAP_PUSH_DELIVER](https://developer.android.com/reference/android/provider/Telephony.Sms.Intents) enters a permission-protected receiver. It parses Notification.ind, checks duplicate transaction or location, applies retrieval preferences and posts an alert subject to privacy, mute and foreground rules. Retrieve.conf parts are staged and saved before the header is marked retrieved. Tests inject notification bytes at the production handler boundary and use the real download callback, provider, media cache and notification manager. Radio delivery and carrier acknowledgement are outside the lab.
- **Privacy and isolation.** Logs include stage, subscription ID, byte counts, result and HTTP status. No payloads, recipient lists, subjects, URLs or filenames are needed. The mock has no request log or persistent message store. The debug source set owns the HTTP implementation, loopback policy, scenarios and shortened deadline. The release transport inherits native dispatch only. Test assets live in test source sets.

## Independent checks

The fixed binary Send.req and Send.conf vectors under `src/test/resources/mms` were assembled independently of Flow's writer using WSP field values and AOSP conventions. The Send.req uses a fixed date, transaction, one PLMN address, a SMIL root and a text part. The JVM suite compares the complete byte sequence. The Python reader independently checks field lengths, address types, multipart parameters, unique IDs, XML links and actual PNG, MP3 and MP4 bytes against test assets. Its negative tests corrupt the address, content type, quoting, references and lengths. Notification.ind and Retrieve.conf are fixed synthetic fixtures. These are scoped interoperability checks, not carrier captures or a full OMA conformance suite.

## Real network checklist

Use approved test SIMs and recipients. Check each SIM separately, including non-default data selection, mobile data off, roaming policy and missing APN. Record dispatch, result code, HTTP status and confirmation presence without payloads. Confirm service URI grants, successful retrieval after a real WAP push, group thread identities, media playback, restart during transfer and any delivery reports on the receiving handset. Verify subject-only and size boundaries per carrier. A successful submission is not proof of recipient delivery.
