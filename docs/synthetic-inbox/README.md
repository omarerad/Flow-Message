# Synthetic inbox results

The 20 December 2026 x86_64 emulator run matched **39 of 39 checks** on [520 synthetic conversations](conversations.csv). The [full results](results.csv) count distinct expected IDs, returned rows, missing IDs, unexpected IDs and duplicates. There were no unexpected IDs or duplicates.

| Area | Checks passed | Result |
| --- | ---: | --- |
| Smart | 11/11 | 40 conversations per category. All 40 transaction messages produced movements. |
| Dedicated OTP detection | 1/1 | All 40 OTP messages matched. |
| All and Unread | 2/2 | 520 and 40 respectively |
| Chats | 8/8 | Unknown returned 480. The other seven returned 40 each. |
| SIM subscription filters | 2/2 | 40 each for simulated IDs 41 and 87 |
| Date | 12/12 | 40 to 400 per filter, including 80 in the custom range |
| Custom | 3/3 | 40 each for keywords, sender list and the keyword rule restricted to a subscription |

## OTP regression

The first run missed all ten examples of the phrase `Use 731202 as your login OTP`. Both detection paths now recognize them. The JVM cases also verify leading zeroes and reject instructions involving an order reference or login ID. The Smart Inbox index version changed from 3 to 4 so cached classifications are refreshed on the next read.

## Transactions and expense banner

The 40 BDT SMS records produced ৳190 in purchases and ৳210 in other debits, making ৳400 total money out. The ৳420 received was ordinary incoming money. None was identified as salary or payroll, so the Income value was ৳0.

A separate [Compose test](../../android/app/src/androidTest/java/com/flowmessage/ExpenseBannerTest.kt) rendered eight days of payments, one salary credit and one additional debit. All ten inputs passed the Smart classifier and financial parser. The screenshot showed ৳24,850 expenses, ৳42,500 income and ৳27,300 money out. The details sheet showed ৳15,200 net cash flow and a ৳5,230 highest expense. The test invoked the eye control twice, verified that masked amounts disappeared from accessibility labels, and opened the details sheet. It supplied each of the six period selections through Compose state and checked the displayed values. It did not automate the calendar picker or restart the app to test privacy persistence.

## Scope and reproduction

[SyntheticInboxTest](../../android/app/src/androidTest/java/com/flowmessage/SyntheticInboxTest.kt) generates one SMS per thread with four English templates per Smart category and 40 each for draft and failed states. IDs 1–440 correspond to Smart categories. Flags and dates overlap across views. The calendar uses 19 March 2025, UTC and US weeks. The CSV prefixes phone numbers with `tel:` for spreadsheet safety. Message types 1, 3 and 5 represent incoming, draft and failed SMS.

The test uses an in-memory Room database and a read-only provider. It exercises the inbox reader, fixed tab results, and the OTP candidate hints and detector. It does not seed the visible inbox, exercise carrier hardware, query a live OTP provider, or test multilingual messages, MMS or multi-message histories. The two subscription rules test matching independently of Android slot discovery.

Run these classes on an API 29+ x86_64 emulator from the Android directory, with the emulator selected.

```powershell
$env:ANDROID_SERIAL = "emulator-5554"
.\gradlew.bat :app:connectedDebugAndroidTest -PtargetAbi=x86_64 "-Pandroid.testInstrumentationRunnerArguments.class=com.flowmessage.SyntheticInboxTest,com.flowmessage.InboxIndexTest,com.flowmessage.ExpenseBannerTest"
```
