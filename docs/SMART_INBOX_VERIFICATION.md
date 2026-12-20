# Smart Inbox implementation and verification

20 December 2026 · Flow Message Android 1.4.0 (12) · local working tree

## What changed

Long-press All or Unread to manage tabs. General settings opens the same editor. Unread stays fixed. The picker contains Smart, Chats, Date and Custom. The indicator follows the pager, each page scrolls vertically and Done applies the draft. The expense switch appears only with Transactions selected. Swipe between tabs retains its existing immediate preference behavior.

- Smart covers Personal, Transactions, OTP, Promotions, Orders, Bills, Travel, Telecom, Security, Appointments and Updates.
- Chats covers favourites, contacts, unknown senders, groups, drafts, unanswered personal requests, failed sends and pinned threads. Multiple usable SIMs expose subscription-based choices. A single SIM can still restrict a custom rule.
- Date includes today, yesterday, this week, 7 and 15 days, this and last month, rolling 3 and 6 months, this and last year and a custom range. Calendar bounds use the local zone and half-open intervals. Date tabs now search message history.
- Custom supports literal sender and keyword lists, exclusions, any/all groups, optional subscription, editing, reordering within custom tabs, hiding and confirmed deletion. Save in the editor updates the draft. Done persists it. A sender or included phrase satisfies its group. Exclusions veto a match and the SIM restriction always applies.
- Message details offers manual category selection, Uncategorized, automatic detection and financial exclusion when enabled. A category correction alone cannot turn an arbitrary amount into an expense.

## Data and privacy

Room migration 7 to 8 adds inbox_index with a message ID primary key, timestamp, content/context signature, classification, rule version and category/time index. SMS and MMS use separate ID prefixes. The existing app settings store retains tab IDs, rules, date selection, summary visibility and corrections. Legacy tab IDs remain readable. No new network service, permission, dependency or model is needed.

The reader works on IO, limits batches to 192, reads recent messages first per provider and commits changed classifications after each batch. Returning to a partially indexed database reuses valid rows. Current provider messages determine matches, so orphaned index rows do not produce results. There is no automatic purge of all orphaned metadata. The signature is a cache invalidation hint. It cannot guarantee unique identification when IDs and timestamps are reused.

Normal inbox access remains available while the index warms. Message filters keep the latest matching preview, matching unread count and message target per visible thread. Existing chat navigation opens the target. OTP retains its dedicated rows and existing cleanup policy. The reader excludes inaccessible, archived, blocked, locked, reported and tombstoned messages. The app has Android backup disabled. Automatic financial data stays in memory. Manual edits and rules use the existing private settings storage, without a separate encryption layer. Classification rows contain no message bodies, OTP values or full account numbers.

## Detection and limits

Rules normalize Unicode, digits, formatting characters and whitespace. OTP detection reuses the existing extractor with an extra payment-code pattern. Commercial language, account activity, bill states and paired subject/action evidence inform category decisions. Personal uses contact, direction, conversational and replyability signals. Scores are heuristic and close conflicts can remain uncategorized. The engine stores one primary category. It does not yet persist secondary classifications or use full sender history.

UI resources cover all 24 resource sets including base English and British English. The automated examples cover English, Bengali and mixed text, Bengali and Arabic digits, and common international separators. Other scripts and languages have partial keyword or OTP coverage. No comprehensive real-world precision, recall or language parity has been established. The source language list is broader than the tested data. In particular, localized payment status and financial extraction outside English and Bengali need native-speaker fixtures. The translations have not received a native-speaker review.

## Financial accounting

When Transactions and its summary are enabled, only incoming automatically classified financial messages enter extraction. Failed, pending, negated and ambiguous events are filtered conservatively. Explicit purchase or payment evidence and separate fees can count as expenses. Generic credits are distinct from salary income, and debits and withdrawals can count as money out without adding principal to spending. Amounts use BigDecimal and separate currencies. A bare dollar symbol does not imply USD. No exchange rates are fetched.

Deduplication uses reference, amount, currency and direction. Linked refunds reduce spending up to the original principal. Reference reuse, unrelated merchants using the same reference, late refunds and incomplete evidence remain limitations. There is no automatic proof of ownership across accounts. Users can mark internal transfers, change amounts, currency and type, count a record separately, exclude or reset it. Amounts default to masked. Reveal them to edit. The breakdown opens the corresponding source message. Period and currency changes use the in-memory ledger.

The compact card shows total expenses, income and money out. The eye also hides the spending curve, which uses daily aggregates on days with records. The detail sheet holds the currency selector, prior-period spending, daily average, net cash flow, highest expense and transaction breakdown. Review of unmatched messages is limited to a warning and the source conversations. The engine does not maintain a complete status ledger or automatically reconcile all refund and transfer patterns.

## Verification

- The x86_64 debug APK was installed over the existing emulator app. The JVM suite passed 174 tests with no skips. Eight Smart Inbox tests include the 14 example messages, custom rules, settings serialization, date bounds, mixed-language text, regional amounts, exact arithmetic, duplicates, refunds, corrections and exclusions.
- Nine targeted Android tests passed on emulator-5554. InboxIndexTest, SpamProtectionTest, ChatCalendarTest and ExpandedLocalesTest covered index replacement, v6 through v8 migration, calendar boundaries and locale resources. The entire instrumentation suite was not run. Some other tests seed thousands of messages or exercise unrelated hardware and services.
- ARTEMIS hierarchy inspection and ADB verified the modal, switching sections, independent scrolling, stationary footer, draft retention, summary visibility, masked empty state, custom keyword results and persistence. The temporary Bench rule was removed and the emulator returned to All and Unread. Autonomous ARTEMIS lacked a provider key. No physical device was changed.
- The last JVM microbenchmark classified 10,000 synthetic shipping messages in 595 ms on the host. This is a single run without provider, Room, UI or startup cost. The emulator's initial scan took tens of seconds. Later reads reused the index. Peak memory, power, latency percentiles and hundreds-of-thousands scale remain unverified. Full provider traversal still occurs on filter changes and some updates. The ledger and matched thread collections grow with results.
- The x86_64 debug APK measured 62,835,722 bytes before the full feature and 62,599,246 after it. The baseline already included the segmented picker and other local changes. The difference is not an isolated feature-size measurement.

## Build checks before the four-section picker and banner revision

Debug lint finished with zero errors, 389 warnings and four hints. XML validation found the same 55 keys across all 24 resource sets. The GitHub release configuration assembled all five unsigned packages with release shrinking. Play release Kotlin compilation passed. Play packaging, signing and installation were not tested.

| Unsigned release target | Bytes |
| --- | ---: |
| armeabi-v7a | 28,462,961 |
| arm64-v8a | 30,019,369 |
| x86 | 35,677,364 |
| x86_64 | 31,313,245 |
| Universal | 80,370,630 |

The previous signed, optimized 1.4.0 packages were 31,458,384 bytes for armeabi-v7a, 32,900,166 for arm64-v8a and 88,570,112 for universal. The signing and packing paths differ. Use the debug comparison above for the same build configuration.

## Files

Paths below are relative to android/app/src/main/java/com/flowmessage unless otherwise indicated.

| Area | Files |
| --- | --- |
| Models | data/model/HomeMessageFilter.kt, Models.kt, SmartInbox.kt, ExpenseTotals.kt |
| Storage | data/local/AppDatabase.kt, InboxIndex.kt, di/AppModule.kt, android/app/schemas/com.flowmessage.data.local.AppDatabase/8.json |
| Providers | data/repository/impl/InboxReader.kt, MmsProviderRepository.kt, TelephonySmsRepositoryImpl.kt |
| Home | ui/screens/home/HomeScreen.kt, HomeViewModel.kt, HomeTabsModal.kt, RuleEditor.kt, ExpenseBanner.kt, ExpenseSummary.kt, ExpenseEditor.kt |
| Chat | ui/screens/chat/ChatDrafts.kt, ChatScreen.kt, ChatViewModel.kt, CategoryCorrection.kt |
| Other UI | ui/components/CollapsibleHomeHeader.kt, ui/screens/settings/GeneralScreen.kt, SettingsViewModel.kt |
| Resources | android/app/src/main/res/values*/home_sections.xml and smart_inbox.xml |
| Verification | SmartInboxTest.kt, ExpenseBannerTest.kt, InboxIndexTest.kt, SpamProtectionTest.kt, COMPILATION_LOG.md |
| Lint fixes | voice/NeuralVoice.kt uses one logging tag. android/app/src/debug/res/xml/mms_network.xml explicitly limits the loopback exception to the exact host. |

## Remaining device checks

Verify real dual-SIM/eSIM replacement, MMS variants, restricted contacts access, privacy transitions and restored backups. Exercise actual financial notifications with consent, masked accessibility output, large fonts, RTL, small windows and all wallpaper treatments. Run sustained indexing, deletion, interruption and battery tests before distribution. No signed release was published.
