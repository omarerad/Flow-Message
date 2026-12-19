# Offline Read Aloud measurements

19 December 2026 · emulator-5554 · API 37 x86_64 · Sherpa-ONNX 1.13.3 · CPU

## Method

Profileable, non-debuggable app signed with the development key, internal voice evaluation enabled. One cold session and one immediate repeat per fixture, in the same order, three threads at 1×. Cold means a fresh model in a running process. Shared native code, eSpeak and filesystem pages can already be warm. Each variant ran in its own process. These are individual observations with emulator scheduling noise.

The ten-word English input is identical for all English rows. The other rows use the catalogue's Arabic and Persian samples. Tests use pinned archives or installed packs, verify the unpacked digest before inference and never read the SMS database. The controller test separately exercises preferences, validation, language checks, audio focus and route checks.

All times are milliseconds. Prep includes normalization, detection and chunking, outside the engine clock. Load includes native setup. PCM is elapsed from session ready to the first usable buffer. Play is elapsed from engine entry to AudioTrack.play(). Head is elapsed to the first observation of the playback head passing the first sample above 0.001 absolute amplitude. This is a mixer estimate. Neither measurement includes a microphone or physical output latency. The original player lacked the head probe.

Synthesis is accumulated generation time, including callback handling. RTF divides it by generated audio duration. CPU is process CPU milliseconds through play, so CPU / play × 100 can exceed 100% on multiple cores. RSS and process high-water RSS are sampled at play in MiB. High-water RSS is cumulative across models, so it cannot establish an isolated model peak.

| Variant | Voice | Run | Prep | Load | PCM | Play | Head | Synthesis | RTF | CPU | RSS | High-water | Underruns |
|---|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| Before | Kokoro INT8 | Cold | 366 | 1558 | 2812 | 4611 | — | 4088 | 0.858 | 7312 | 530 | 537 | 0 |
| Before | Kokoro INT8 | Warm | 16 | 0 | 2828 | 3087 | — | 4111 | 0.863 | 5500 | 600 | 600 | 0 |
| Before | Nabra INT8 | Cold | 2 | 957 | 1123 | 2090 | — | 1534 | 0.398 | 4134 | 432 | 599 | 0 |
| Before | Nabra INT8 | Warm | 2 | 0 | 1218 | 1230 | — | 1644 | 0.427 | 3368 | 534 | 599 | 0 |
| Before | Piper Amir | Cold | 2 | 810 | 129 | 948 | — | 127 | 0.047 | 1204 | 360 | 599 | 0 |
| Before | Piper Amir | Warm | 3 | 0 | 125 | 134 | — | 124 | 0.044 | 333 | 358 | 599 | 0 |
| Before | Kitten Nano INT8 | Cold | 2 | 677 | 724 | 1414 | — | 1177 | 0.296 | 2221 | 323 | 599 | 0 |
| Before | Kitten Nano INT8 | Warm | 2 | 0 | 705 | 712 | — | 1155 | 0.303 | 1436 | 333 | 599 | 0 |
| Before | Kitten Micro | Cold | 2 | 721 | 865 | 1597 | — | 1295 | 0.301 | 2522 | 354 | 599 | 0 |
| Before | Kitten Micro | Warm | 1 | 0 | 867 | 878 | — | 1289 | 0.299 | 1719 | 357 | 599 | 0 |
| Before | Kitten Mini | Cold | 2 | 755 | 1440 | 2208 | — | 2230 | 0.618 | 3548 | 396 | 599 | 0 |
| Before | Kitten Mini | Warm | 3 | 0 | 1404 | 1419 | — | 2195 | 0.608 | 2642 | 427 | 599 | 0 |
| After | Kokoro INT8 | Cold | 368 | 1746 | 2413 | 4184 | 4224 | 4258 | 0.877 | 6116 | 527 | 530 | 0 |
| After | Kokoro INT8 | Warm | 3 | 1 | 2433 | 2451 | 2548 | 4327 | 0.892 | 4284 | 558 | 558 | 0 |
| After | Nabra INT8 | Cold | 2 | 1111 | 505 | 1630 | 1677 | 1641 | 0.426 | 2517 | 430 | 563 | 0 |
| After | Nabra INT8 | Warm | 3 | 0 | 531 | 541 | 598 | 1665 | 0.432 | 1415 | 537 | 563 | 0 |
| After | Piper Amir | Cold | 3 | 755 | 134 | 901 | 945 | 133 | 0.054 | 1183 | 360 | 563 | 0 |
| After | Piper Amir | Warm | 2 | 0 | 125 | 136 | 174 | 125 | 0.048 | 349 | 357 | 563 | 0 |
| After | Kitten Nano INT8 | Cold | 1 | 673 | 527 | 1220 | 1377 | 1117 | 0.297 | 1910 | 314 | 563 | 0 |
| After | Kitten Nano INT8 | Warm | 2 | 0 | 546 | 562 | 709 | 1150 | 0.305 | 1197 | 332 | 563 | 0 |
| After | Kitten Micro | Cold | 2 | 759 | 605 | 1376 | 1480 | 1231 | 0.286 | 2122 | 341 | 563 | 0 |
| After | Kitten Micro | Warm | 3 | 0 | 624 | 637 | 743 | 1247 | 0.290 | 1339 | 352 | 563 | 0 |
| After | Kitten Mini | Cold | 3 | 677 | 1434 | 2127 | 2239 | 2610 | 0.671 | 3440 | 376 | 563 | 0 |
| After | Kitten Mini | Warm | 2 | 0 | 1306 | 1323 | 1418 | 2454 | 0.631 | 2511 | 421 | 563 | 0 |

## Controller and pipeline

The selected Kitten Mini manual controller case took 3,712 ms to the start event before changes. The final profileable run took 3,479 ms cold and 1,546 ms after explicit preparation (1,221 ms). The latter preparation can overlap app startup. The tests call the controller with synthetic text, so they exclude menu rendering and real touch latency.

Cold elapsed checkpoints were preferences 7 ms, speaking state 238 ms, dispatcher 238 ms, catalogue 289 ms, validation 386 ms, normalization 402 ms, language result 1,951 ms, inference entry 1,953 ms, first PCM 3,443 ms, focus 3,451 ms, track 3,464 ms, first write 3,465 ms, play 3,468 ms and speech head 3,504 ms. In parallel, the model setup clock measured 122 ms through frontend preparation, 273 ms through native library initialization and 1,232 ms through session creation. The integrity check took 342 ms. Warm acknowledgement was 3 ms and speech head 1,583 ms. The cold UI target was missed during simultaneous activity startup. The former extra main-thread dispatch took 1,104 ms in an intermediate run, versus under 1 ms after dispatching directly to IO.

The current app has no 10–15 second offline timeout. The previous player could wait up to six seconds after generating the first phrase. Its five-second write and drain watchdogs only bound stalled output. Other contributors include startup contention, first detector use, full fingerprint checks for unrelated voices, native setup and synthesis. The original 15-second report was not reproduced. The earlier 13.4-second automatic SMS observation in VOICES.md involved concurrent builds and a different focus boundary.

Sherpa exposes ONNX session creation, dictionaries and token initialization in one constructor. Phonemization and inference share a JNI call. The AAR exposes no independent clocks for those substeps. Callback delivery is sentence/batch based. A single utterance may return all samples together. The player keeps bounded phrase fallback, uses the callback only once per delivered block and discards the aggregate if callbacks supplied it. A running native batch cannot be forcibly interrupted safely.

## CPU and continuity

Kitten Mini warm play for 1, 2, 3 and 4 threads was 1,840 / 1,539 / 1,446 / 1,410 ms. Corresponding process CPU was 1,857 / 2,271 / 2,712 / 3,142 ms. Retained the half-core policy capped at three. Four saved 36 ms for 430 additional CPU ms. No provider or graph changes were justified. ARM64 NEON, physical routing, thermal throttling, battery, acoustic output, native language quality and low-memory eviction timing need hardware validation. The two- and three-minute idle windows are starting settings. Supertonic and Tiny-Ava have no active adapters.

At 1.5× in airplane mode, Nano started the greeting, OTP, 50-, 100- and 200-word cases at 800, 825, 542, 549 and 540 ms. All completed with zero reported underruns. The first 200-word attempt was interrupted by another instrumentation invocation and was rerun. The repeated paragraphs took 52.77 s through drain. Switch tests exercised speakers within two Kitten packages, package replacement, disabling offline speech and restoring the prior selection.

## Reproduce

Build in android with `gradlew.bat -PtargetAbi=x86_64 -PinternalVoiceEvaluation=true -PvoiceProfile=true :app:assembleDebug :app:assembleDebugAndroidTest`. Install both APKs on a disposable emulator. Use installed packs or stage the pinned archives as `cache/<id>.tar.bz2` before switching to non-debuggable mode. Enable `adb shell setprop log.tag.FlowSpeech DEBUG` only during measurement. Logcat tags FlowSpeech and VoiceBenchmark contain timing counters and synthetic fixture identifiers.

```
adb shell am instrument -w -e class com.flowmessage.voice.VoiceLatencyTest#measure -e latency kitten-mini -e cases 1,1 -e threads 1,2,3,4 com.axeon.flowmessage.test/androidx.test.runner.AndroidJUnitRunner
adb shell am instrument -w -e class com.flowmessage.voice.VoicePlaybackTest#manualReadAloudStartup -e manual yes -e warm yes com.axeon.flowmessage.test/androidx.test.runner.AndroidJUnitRunner
```

Cases 0–5 select greeting, ten, fifty, one hundred, two hundred words and OTP. Omit the warm argument for cold. Rebuild without the two evaluation properties to restore normal debug behavior.
