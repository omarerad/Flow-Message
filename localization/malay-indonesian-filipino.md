# Malay, Indonesian, and Filipino localization

Flow Message uses Android string and plural resources, the existing Compose language picker, Android's per-app language settings, and AppCompat locale persistence on older Android versions. The settings entries are Bahasa Melayu (`ms-MY`), Bahasa Indonesia (`id-ID`), and Filipino (`fil-PH`). The app maps `in` to Indonesian and `tl` to Filipino when reading locale preferences. The Indonesian catalog uses the Android qualifier `values-in-rID`. The Malay and Filipino catalogs use `values-b+ms+MY` and `values-b+fil+PH`.

| Catalog | String resources | Plural resources | Coverage |
| --- | ---: | ---: | ---: |
| English source | 1,063 | 8 | Baseline |
| Malay | 1,063 | 8 | 100% |
| Indonesian | 1,063 | 8 | 100% |
| Filipino | 1,063 | 8 | 100% |

These counts cover the translatable default Android resource catalog. Some features still supply UI text directly from Kotlin. Coverage of the resource catalog and coverage of the full interface are distinct.

## Terminology

- Malay uses *Tetapan*, *Mesej*, *Kenalan*, *Padam*, *Muat turun*, and *Sandaran*.
- Indonesian uses *Pengaturan*, *Pesan*, *Kontak*, *Hapus*, *Unduh*, and *Cadangan*.
- Filipino uses *Mga setting*, *Mga mensahe*, *Pag-uusap*, and *Paalala*. Familiar terms such as *notification*, *widget*, *backup*, *storage*, and *attachment* appear where they fit the screen. Action labels use forms such as *I-save*, *I-block*, and *Kopyahin*.
- Flow Message and FlowMessage follow the source branding. SMS, MMS, SIM, OTP, PIN, Material You, GitHub Releases, and selected theme names retain their spelling. The validator lists approved unchanged entries. Shared vocabulary accounts for 160 Malay and Indonesian catalog entries that differ from English. The Android share description is the only shared value in that set with 45 or more characters.
- The translations have had a text review. A native review is still needed, particularly for Filipino technical wording, blocking exceptions, privacy and permission explanations, and compact widget labels.

## Implementation

- `Models.kt`, `AppLocales.kt`, and `res/xml/locales_config.xml` define and resolve the locale choices. Existing locale persistence drives both the app and localized Android resource contexts.
- `WidgetData.kt`, `DesignedWidgetViews.kt`, `CatalogWidgetViews.kt`, and `ReminderWidgets.kt` use localized labels for live widget actions, empty states, reminder status, and content descriptions. Two default catalogs, `widget_runtime_strings.xml` and `message_runtime_strings.xml`, add previously hardcoded labels.
- `NotificationHelper.kt` resolves the automatic-backup channel name from the persisted locale and updates the existing channel. The other channel labels, descriptions, and notification actions already use the localized notification resource context.
- `SearchText.kt` adds NFC-aware case-insensitive matching for the inbox, chat, and blocklist via `InboxSearchMatcher.kt`, `HomeViewModel.kt`, `ChatViewModel.kt`, and `BlockAddress.kt`. Matching compares text in memory. The original message, contact name, and phone strings are used for display, storage, and transmission. Accents remain significant, including the difference between `n` and `ñ`.
- `ChatScreen.kt` and `NotesListScreen.kt` use resources for the conversation empty state and prominent Notes and Reminders labels and accessibility descriptions.
- `validate_localizations.py` checks key parity, registration consistency, quantities, formatting arguments, empty strings, malformed XML, replacement characters, and retained English text. `--allow-missing` reports existing gaps in older languages while keeping all three new locales strict.

The implementation bundles strings offline and reuses the existing fonts, layouts, date and time options, and Android regional formatting. The language choice does not supply a dialing region. Regional formatting for every screen, font scaling, TalkBack, mixed-direction content, and the complete widget and notification flows still need device coverage.

## Remaining scope

Complete localization requires another pass over in-code strings. Examples include the theme editor, scheduled-message dialogs, the note editor, remaining reminder actions, widget configuration and preview copy, and some MMS and accessibility labels. Existing Arabic and Persian entries in this checkout cover blocking and spam resources. They are absent from the full-app picker, so a Persian or Arabic to LTR transition cannot be verified through that picker. APK variant, OEM, Android-version, foldable, tablet, and font-scale coverage is limited to the checks recorded in the compilation log.
