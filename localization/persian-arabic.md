# Persian and Arabic localization

Flow Message uses its Android resource catalogs and existing app language picker for فارسی (`fa-IR`) and العربية (`ar`). The Persian catalog lives in `values-fa`, so it also serves requests for the base `fa` language. Arabic uses `values-ar`. Android 13 and later use the platform's per-app language setting. Older versions use the existing AppCompat preference mechanism.

| Catalog | String resources | Plural resources | Catalog coverage |
| --- | ---: | ---: | ---: |
| English source | 1,676 | 8 | Baseline |
| Persian | 1,676 | 8 | 100% |
| Arabic | 1,676 | 8 | 100% |

The count includes translatable Android resources. It excludes user content, explicit nontranslatable resources, and copy embedded directly in Kotlin.

## Language and terminology

- Persian uses contemporary vocabulary such as «تنظیمات»، «پیام»، «مسدود کردن»، and «یادآور». The catalog uses Persian ی and ک and zero-width non-joiners where the spelling calls for them.
- Arabic uses Modern Standard Arabic terms such as «الإعدادات»، «الرسائل»، «حظر»، and «التذكيرات». It has rules for zero, one, two, few, many, and other. Persian has one and other. The catalog validator checks quantity sets and formatting arguments.
- FlowMessage, Flow Message, QR, PIN, APK, SMS, MMS, TTF, OTF, format identifiers, and branded terms such as Material You retain their source spelling where they identify products, file types, or technical standards.
- Existing translations of the blocklist and spam controls were retained. The new catalogs fill missing bulk-blocking labels and cover app resources for the inbox, settings, onboarding, notifications, reminders, palettes, backup and restore, and widgets.
- Native-language review remains outstanding. Priority areas include Arabic quantity phrasing, Persian wording in privacy and backup flows, and labels with limited widget or toolbar space.

## Direction, formatting, and search

- `AppLocales.kt` and `MainActivity.kt` derive resource and Compose layout direction from the effective locale. Existing direction-aware navigation animations, gesture components, and bubble shapes consume the shared direction.
- `MessageBubble.kt`, `OtpMessageRow.kt`, `QuickMessageComposer.kt`, and `ComposeScreen.kt` use content-based direction for message text. Verification codes use LTR display. The recipient field has an LTR fallback for input without strong directional characters, such as a phone number. The stored and transmitted text is unchanged.
- `DesignedWidgetViews.kt` mirrors widget element placement and bubble tails, applies direction-aware alignment, and formats the counter with the active locale's digits. It uses standard text rendering in RTL in place of bitmap dot lettering so the system can shape joined scripts. Font assets and font licensing are unchanged. Widget actions and notification copy use the existing localized resource context.
- `DateFormatter.kt` uses Android ICU for Persian and Arabic date display. The configured date layout and stored instant are preserved. Persian defaults to Solar Hijri and Arabic defaults to Gregorian. An explicit locale calendar preference takes precedence when present. Date formatters are cached per thread and refreshed when the locale or timezone changes. `TelephonySmsRepositoryImpl.kt` uses the same formatter for Persian and Arabic conversation timestamps. Calendar and time pickers still require separate verification.
- `SearchText.kt` compares canonical text and folds common Arabic/Persian yeh and kaf variants, Arabic vowel marks, tatweel, and Persian half-spaces for matching. Displayed and stored text remains the original.
- `ScheduledScreen.kt`, `ChatScreen.kt`, and `ComposeScreen.kt` move visible prompts and actions into `composer_runtime_strings.xml`. Malay, Indonesian, and Filipino translations accompany these newly extracted strings.

## Verification

- Resource validation and 133 unit tests passed. Debug lint still reports 12 pre-existing missing launcher shortcut translations in older locales. The final debug and unsigned release APKs include both RTL locales and the three Southeast Asian locales previously added.
- Tested on `Messaging_Notifications_API_37`, an Android 17 x86_64 emulator. Checked mirrored General settings, Persian-to-Arabic language-picking, return to English LTR, Persian settings at 150% font scale, and Solar Hijri inbox dates. The app locale and font scale were restored after testing.
- An unsent composer fixture containing Persian, Arabic, English, a phone number, and encoded plus, ampersand, and percent characters rendered in both languages. The message-prefill URI now parses its encoded scheme-specific part so each recipient and body parameter is decoded once.
- The existing widget rendering instrumentation passed in both locales across all ten style and brightness combinations for eight widget types. Two existing notification channel tests passed with Persian selected. These checks covered rendering and channel settings. Full launcher-host interaction and actual message delivery remain unverified.
- The debug APK is 42,775,379 bytes, up 155,004 bytes from the previous x86_64 build. The unsigned release APK is 16,506,727 bytes and is preserved under `android/app/build/localization-verification/1.2.1-rtl-20261218-141737/`.

## Remaining scope

The follow-up extracted 594 resource entries from Kotlin across chat menus, conversation and archive screens, reminders, scheduling, notes, appearance and theme editing, chat bubble settings, avatar presets, haptic controls, widget previews and actions, notification diagnostics, accessibility labels, chat and scheduling feedback, and media actions. Persian and Arabic each validate against all 1,684 entries. The source catalog for the extracted entries is shared with older locales, which keep the English wording they previously received from Kotlin.

The interface-wide audit remains open. Examples include some appearance labels, portions of widget configuration, profile-sharing copy, and feedback from platform and background errors. The emulator checks covered tap and long press in chat, selection mode, warm and cold launches with an encoded SMS prefill, Arabic reminder and bubble settings, and widget rendering in both locales. Native-language review and wider Android, OEM, and form-factor coverage remain outstanding.

An intent sent immediately after changing the app language and installing the APK opened the inbox once. Resending it opened the composer with the exact body. Cold launches in both locales succeeded in separate runs.
