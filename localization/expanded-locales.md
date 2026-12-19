# Flow Message localization review

19 December 2026 · Android 17 · Medium_Phone_API_37.0 · x86_64

## Bundled resources

| Language | Locale | Keys translated or intentionally shared | Android plural categories |
| --- | --- | ---: | --- |
| Türkçe | tr | 1,806/1,806 | one, other |
| Русский | ru | 1,806/1,806 | one, few, many, other |
| Deutsch | de | 1,806/1,806 | one, other |
| Italiano | it | 1,806/1,806 | one, many, other |
| Polski | pl | 1,806/1,806 | one, few, many, other |
| Tiếng Việt | vi | 1,806/1,806 | other |
| Українська | uk | 1,806/1,806 | one, few, many, other |
| ไทย | th | 1,806/1,806 | other |
| Nederlands | nl | 1,806/1,806 | one, other |
| Română | ro | 1,806/1,806 | one, few, other |

Each locale has 33 XML files. Counts include 1,798 strings and eight plural resources, including the incoming speech announcement and two later conversation settings labels. The base catalogue has no translatable string arrays. Android resources are bundled offline. No new SDKs, models, permissions, fonts or runtime translation services were added. Existing system and regional choices remain available. The selector uses the existing search field and selection cards. The English language name, native name and locale code are searchable.

## Review

1. Source review mapped resource names to Kotlin and XML references and identified action, status and destination contexts. Some dormant resources had no direct reference. The [glossary](expanded-glossary.psv) records the terms used as a starting point.
2. Linguistic checks covered grammatical forms, confirmation polarity, placeholders, diacritics and shared names. The German editor now uses Design consistently. Android’s own Copy and Cancel labels matched all ten translations on API 37. Six Turkish lint warnings flag valid repetitions such as “tek tek”. A native speaker has not verified these translations. Regional terminology for blocking, retention, privacy, restore and voice prompts merits human review.
3. Emulator captures covered General, the language selector, the inbox and overflow menu in all ten languages plus Arabic and Persian. German was selected by searching for German and persisted through app restart and debug reinstall. System Default was restored. The German General screen was also checked at 840×1700 with 140% text, 1920×1080, 2000×2160 and 2100×3000. Settings text can wrap with a gap before switches. The inbox menu now allows long labels to wrap. Lexend and Android fallback remain unchanged.

Run `python android/tools/validate_localizations.py --expanded-only` for the strict ten-locale check. The full legacy check still reports 106 older missing resources each in Spanish, French, Brazilian Portuguese, both Chinese variants, Japanese and Korean, six guide strings each for Malay, Indonesian, Filipino, Persian and Arabic and retained wording in four older entries. No existing translation was removed.

ExpandedLocalesTest exercises English and native searches, tags, layout direction, glyph samples, dynamic arguments and all eight compiled plural resources for 0, 1, 2, 3, 4, 5, 11, 12, 21, 22, 25, 100 and 101. The localization build passed 160 JVM tests and both device tests. Debug lint returned zero errors, 379 warnings and four hints. Visual review remains incomplete for the full screen, widget, wallpaper and theme matrix, physical devices, hinges, older APIs and accessibility services. Startup and memory deltas were not benchmarked.

## APK size

Unsigned internal R8 artifacts with matching ABI splits and voice evaluation enabled. These measurements isolate the localization iteration before date grouping and the subsequent menu wrapping fix. Each variant grew by 1,082,376 bytes (about 1.03 MiB).

| Variant | Baseline bytes | Localized bytes |
| --- | ---: | ---: |
| arm64-v8a | 33,554,642 | 34,637,018 |
| armeabi-v7a | 31,846,360 | 32,928,736 |
| x86 | 36,033,992 | 37,116,368 |
| x86_64 | 35,859,967 | 36,942,343 |
| Universal | 91,122,764 | 92,205,140 |

Local artifact directories are `.release-prep/1.3.1-voice-adaptive-20261219-132410` and `.release-prep/1.3.1-locales-20261219-1640`. No publication or push.
