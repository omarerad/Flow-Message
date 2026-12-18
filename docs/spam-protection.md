# Flow Message spam protection

Enable **Automatic spam protection** under **Settings → Spam protection**, directly below **Blocked numbers**. Conservative is the initial sensitivity. This release uses warnings in the conversation. Messages remain in the inbox with normal notifications. The Spam reports view lists explicitly reported messages and supports search, opening the original message, and single or bulk correction. Deletion and manual sender blocking use the existing conversation actions.

## Delivery and privacy

- The existing receivers save assembled SMS and downloaded MMS to Android’s messaging provider. Spam analysis then runs on the receiver’s background dispatcher with a 150 ms coroutine timeout. A timeout, missing asset, or analysis error preserves delivery. MMS analysis uses the subject and available text.
- Room schema 7 adds `spam_metadata` with message IDs and timestamps, a thread ID, a hashed sender key, qualitative risk, signal IDs, version information, and optional feedback. It stores no message body or URL. The migration adds one table and two indexes. Existing entries are left in place and earlier messages are excluded from automatic analysis.
- Explicit reports and corrections are the last 20 decisions in a 90-day window for a sender. An existing outgoing SMS can reduce borderline warnings. Neither history nor the model can trigger a warning alone. Corrections change the local decision and sender evidence. They never retrain the model.
- Manual local blocks take precedence over Allowed senders. Android’s system blocklist can discard messages before app delivery. The classifier leaves both blocklists untouched. Allowed senders suppress future automatic warnings. Reports in protected chats are excluded from the Spam reports page.
- Automatic warnings preserve regular delivery and notification policy. Manual block notification preferences still apply to manually blocked senders. There is no separate automatic-spam alert channel in warning-only mode.
- Detection makes no network calls and adds no permissions or runtime dependencies. The existing link previews are suppressed for messages with active spam warnings. Link opening remains a user action. URL structure can indicate risk and cannot establish a site’s safety.

## Rules and thresholds

Rule set 1 uses normalized temporary text, localized phrase families, bounded structural URL parsing, sender feedback, and transactional evidence. It recognizes selected financial lures, credential requests, delivery and account pressure, urgency, Unicode obfuscation, and link attributes such as embedded brand domains, IP literals, and user information. The parser checks specific domain boundaries for a small impersonation list and makes no claim about a host’s registered owner. Legitimate OTP, transactional, and promotional content suppresses weaker warnings.

| Setting | Evidence required for a warning |
| --- | --- |
| Conservative | Independent scam signals such as a financial lure plus a payment request, or a linked credential request with urgency or deceptive structure |
| Balanced | Also accepts combinations such as a linked credential request, subject to transactional and sender safeguards |
| Aggressive | Also considers weaker combinations corroborated by recent reports or by a model flag alongside a payment or account-pressure signal and a link |

The rule thresholds define qualitative warning bands. They are covered by independent fictitious test cases and have no measured real-world false-positive rate. English has model and rule support. Bengali, Persian, Arabic, and a limited set of Romanized terms have targeted rules. Mixed-script and other languages can match applicable structural rules. Unsupported or uncertain language coverage is conservative.

## Model and evaluation

`uci-fsp1` is a length-normalized multinomial Naive Bayes classifier with hashed word and character 3–5-gram features. Its fixed-size binary occupies **32,784 bytes** and includes a versioned signature and CRC. Runtime inference uses one lazily loaded array of 8,192 float weights, with no native ML runtime. Inference is limited to short messages with English-language indicators.

The reproducible [trainer](../tools/spam/train.py) validates labels, strips common contact and URL tokens from its analysis representation, removes numeric tokens, deduplicates matching normalized texts, and keeps connected groups of similar word-trigram templates in one split. The source has no usable sender, campaign, or collection dates. The Windows host used Python 3.14.8 and a fixed seed. See the [evaluation output](../tools/spam/evaluation.json) for the input checksum, score thresholds, and per-candidate metrics.

Neither candidate produces a calibrated probability. The trainer chooses a cutoff on the separate calibration partition with an observed precision target of 98% and a minimum 20 flagged records. The selected classifier recalled 58 of 88 calibration spam examples at the chosen cutoff, versus 57 for logistic regression. This small difference and equivalent artifact footprint favor Naive Bayes for the baseline. FastText, quantized neural models, and LiteRT were considered for coverage versus packaging and runtime cost. Only the two classical candidates were trained and measured.

| Held-out historical test, 917 messages | Naive Bayes | Logistic regression |
| --- | ---: | ---: |
| Precision | 98.73% | 100% |
| Recall | 69.64% | 69.64% |
| F1 | 81.68% | 82.11% |
| False-positive rate | 0.12% | 0.00% |
| False-negative rate | 30.36% | 30.36% |
| True positives / false positives / false negatives / true negatives | 78 / 1 / 34 / 804 | 78 / 0 / 34 / 805 |

These measures cover the model’s historical benchmark. They exclude runtime language gating, rules, sender evidence, and all modern or multilingual performance. There are no measured language-level, OTP, transactional, or phishing rates for real-world inputs. The unit fixtures cover examples of each without estimating population accuracy. The model’s false negatives and lack of representative modern validation are reasons to ship warning-only.

### Dataset provenance

- **Used.** Tiago Almeida and José María Gómez Hidalgo’s UCI SMS Spam Collection is published with a CC BY 4.0 grant. The archive includes its original attribution request, disclaimers, and liability terms. Training relies on this published license, includes attribution in the app’s bundled notices, and keeps the raw archive out of the project and APK. It is historical, English-dominant, and does not label modern phishing, different types of legitimate messages, or regions. [Source and license](https://doi.org/10.24432/C5CC84)
- **Reviewed.** The 2022 Mishra and Soni collection labels spam, ham and phishing under CC BY 4.0. The card describes multiple upstream sources. Campaign deduplication, provenance, and independence from the training corpus need verification before it can support a separate benchmark. [Dataset](https://data.mendeley.com/datasets/f45bkkt8pr/1)
- **Reviewed.** The multilingual collection includes Bengali and Arabic translations of historical data. Translation descendants of training examples are unsuitable for an independent benchmark. The Bengali smishing collection includes Bengali, English, Banglish and code-mixed samples. Regional, transactional, and synthetic/source breakdowns still need auditing. [Translated collection](https://huggingface.co/datasets/dbarbedillo/SMS_Spam_Multilingual_Collection_Dataset) · [Bengali smishing collection](https://huggingface.co/datasets/shariul-islam/bengali-sms-smishing-dataset)
- **Reviewed.** The Arabic collection lists 494 rows and GPL-3.0. The Persian repository describes research use. Neither was ingested because independent evaluation, data rights, and scope were insufficiently established for this release. [Arabic metadata](https://github.com/KhalidAlsantali/Arabic-SMS-Spam-Data/blob/main/metadata/metadata.yml) · [Persian collection](https://github.com/MahdiyarGHD/sms-spam-dataset)

## Build and verification

| Check | Result |
| --- | --- |
| Default debug APK before and after | 40,737,351 → 40,844,485 bytes, an increase of 107,134 bytes (0.26%) |
| Installable x86_64 debug APK | 42,416,023 bytes in the recorded emulator build. The model entry compressed to 20,368 bytes |
| Release builds | Unsigned, minified ARM64, ARMv7, x86, x86_64 and universal APKs compiled successfully. All five package the versioned model |
| JVM tests | 133 passed |
| Android integration tests | 5 passed, including database migration, persistence, policy precedence and notification checks. The notifications-disabled case was skipped because posting was enabled |
| Android lint | 12 existing missing-translation errors, all in `launcher_shortcuts_strings.xml` |
| Android device | Android 17 / API 37, x86_64 emulator-5556 |

With Wi-Fi and mobile data disabled, the instrumentation benchmark measured 13.4 ms to load and validate the model, 2.1 ms for the first analysis after loading, 1.7 ms average across 400 warm analyses, and 6.9 ms for a longer text fixture. These times exclude provider I/O and radio delivery. The weight array uses 32 KiB. Whole-process memory, battery consumption, and true delivery-burst latency were outside the benchmark.

On the emulator, the settings switch and three sensitivity options were checked. An existing synthetic conversation message was reported, displayed with a chat warning, found in Spam reports, and removed from the report list with **Not spam**. The warning, report, recovery, and migration checks use the existing message and notification infrastructure. The emulator rejected console SMS injection. Real multipart receipt, carrier MMS, Android-discarded system-blocked messages, a full RTL/theme sweep, and older Android versions still need device verification.

Main changes include `SpamClassifier.kt`, `OfflineSpamModel.kt`, `SpamProtection.kt`, and `SpamMetadata.kt`. The SMS and MMS receivers call the classifier after storage. `BlocklistEvaluator.kt`, `AllowedSenders.kt`, and the existing repository and settings screens handle sender policies. Room’s migration and exported schema are in `AppModule.kt` and `7.json`. `ChatScreen.kt`, `SpamScreen.kt`, and the navigation graph expose feedback and review. Locale-specific `spam_strings.xml` files provide the new strings. The trainer and benchmark output are in `tools/spam`. The dependency declarations are unchanged.
