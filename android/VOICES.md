# Offline voices in Flow Message

## Distribution status

The main 1.4.0 APK includes the voice catalogue and runtime. Models download on demand. The project sets internalVoiceEvaluation=true in gradle.properties. Use -PinternalVoiceEvaluation=false for a release without bundled voice support. Public distribution review remains pending. No publisher repository, remote catalogue, trust key or automatic
model update service has been provisioned.

### Model review

| Candidate | Outcome | Evidence and outstanding checks |
|---|---|---|
| KittenTTS Nano INT8 0.8 | Internal Android test | 31,220,690 bytes downloaded, 45,652,547 extracted. English. |
| KittenTTS Micro 0.8 | Internal Android test | 44,423,643 bytes downloaded, 62,667,538 extracted. English. |
| KittenTTS Mini 0.8 | Internal Android test | 67,547,594 bytes downloaded, 99,550,582 extracted. English. Passed after stabilizing the shared phonemizer location. |
| Piper / VITS medium | Internal Android test | Persian Amir, Ganji, Ganji Adabi and Reza Ibrahim. German Thorsten, Spanish Davefx, Brazilian Portuguese Cadu, Faber and Jeff, Russian Denis and Dmitri. All eleven completed local synthesis and playback. |
| [Kokoro 1.1 INT8](https://huggingface.co/hexgrad/Kokoro-82M-v1.1-zh) | Internal Android test | 147,052,523 bytes. English Maple, Sol and Vale, Mandarin ZF 001 and ZM 009. The selected vectors matched rows 0, 1, 2, 3 and 58 byte for byte. All five passed after mapping British English to the eSpeak identifier en. Apache 2.0 model, hexgrad and LongMaoData. |
| [Nabra Arabic](https://huggingface.co/marwanelamami/nabra-82m-sherpa-onnx) | Internal Android test | 82,810,819 bytes. AF MSA row 0. Kokoro frontend with Arabic eSpeak and a vocalized test phrase. Apache 2.0 model, oddadmix and marwanelamami. Unvocalized SMS pronunciation needs review. |
| [Supertonic 3](https://huggingface.co/Supertone/supertonic-3/blob/main/LICENSE) | Excluded | 128,774,318 bytes. The model's OpenRAIL terms require downstream use restrictions and notice. The MIT text inside the archive does not clear the weights. No user agreement or validated adapter. |
| Tiny-Ava | Excluded | The [Android engine](https://github.com/mallahyari/tiny-ava/blob/main/android-app/app/src/main/java/com/oncillaai/tinyava/engine/TinyAvaEngine.kt) opens G2P encoder, decoder and synthesis sessions through the Java ONNX Runtime API. No second runtime added. Full Persian and English frontend compatibility and attribution remain unverified. |
| Bangla, Malay, Filipino and other languages | Pending | No validated Android pipeline. Indonesian is a separate language. |

No model has public distribution approval. The [Nano](https://huggingface.co/KittenML/kitten-tts-nano-0.8-int8),
[Micro](https://huggingface.co/KittenML/kitten-tts-micro-0.8) and
[Mini](https://huggingface.co/KittenML/kitten-tts-mini-0.8) cards declare Apache 2.0.
Each Kitten package includes a LICENSE and README. Credit KittenML for
the model and Xiaomi / k2-fsa for conversion. Review training data provenance
and the separate eSpeak NG GPL terms and corresponding source obligations
before distribution. The weight license alone does not settle those questions.
The app includes license texts in src/main/assets/licenses for Sherpa-ONNX
(Apache 2.0), Microsoft ONNX Runtime (MIT), and eSpeak NG (GPLv3).
A complete third-party notice and source audit remains outstanding.

The Piper generator checks both the converted MODEL_CARD and the original at
[revision f91ed70](https://huggingface.co/rhasspy/piper-voices/tree/f91ed70ea42ea6cd64ed84e69e1d005dade0b9d7)
for CC0 dataset declarations. Those declarations do not establish all base
checkpoint or redistribution rights. Alan was excluded for the commercial
restriction. Paola was excluded because the cards cite different data sources.
Other Piper candidates remain outside this build unless individually verified.
Review the pinned asset revisions, hashes, licenses and file lists in
[voices.json](app/src/main/assets/voices.json).

## Runtime and privacy

The static-link ONNX Runtime variant of Sherpa-ONNX 1.13.3 is pinned by SHA-256 in app/build.gradle.kts.
It keeps a separate libonnxruntime.so for 32-bit x86. The other three ABIs include the runtime in the JNI library.
For multi-part Kokoro playback, when the first render costs at least 60% of its playback time, the player queues about 3.5 seconds of speech or the available remainder before opening the audio route. Cold playback can start later on slower devices. Single-part previews bypass this buffering.
Its [Kotlin API](https://github.com/k2-fsa/sherpa-onnx/blob/v1.13.3/sherpa-onnx/kotlin-api/Tts.kt)
uses the eSpeak data directory supplied by these archives. Revalidate the
frontend before upgrading. Only JNI and ONNX Runtime are needed by this adapter.
No ONNX weights or eSpeak dictionaries are APK assets.

Sherpa initializes eSpeak once per process. All 16 packs have identical
17,991,651-byte language data trees. NeuralVoice verifies the aggregate
fingerprint and moves the first tree into a stable shared directory before
initialization. Later installs discard duplicate trees. Keep this directory
available until process exit. The next process can reclaim it if no pack is
installed. The extracted sizes above include the shared data for each pack.
During development, moving a temporary eSpeak directory after initialization
caused truncated Micro and silent Mini output. Keep the multi-model test in
one process to catch this regression.

System speech remains the default and follows the installed Android engine,
which may use a network. Offline speech never forwards an unsupported utterance
to Android speech. If the selection becomes invalid, the app resets the setting
to Android speech for future requests. The existing SMS receiver checks privacy,
block status, read-aloud conditions and OTP detection before calling speech.
The custom engine reuses the app language detector, skips unsupported text and
plays short in-memory PCM buffers. Android can deny audio focus in background.
WorkManager downloads only fixed catalogue URLs. Files live under
noBackupFilesDir/voicepacks, separate from message storage and backups.

## Maintaining the catalogue

1. Review the model, dataset, any speaker consent conditions and frontend
   licenses separately. Record repository revisions, attribution and notices.
   Check the upstream conversion script and model card. For Kitten, compare
   [speaker order](https://github.com/k2-fsa/sherpa-onnx/blob/v1.13.3/scripts/kitten-tts/v0_8/generate_voices_bin.py)
   to the pinned aliases. IDs 0–7 are Jasper, Bella, Bruno, Luna, Hugo, Rosie,
   Leo and Kiki. These are shared presets. Hiding one preserves the others.
2. Run `python tools/voice_catalog.py` from android with a clean development
   cache in app/build/voices. The generator checks Kitten NPZ rows and
   Kokoro tensor bytes without loading pickle objects, inventories files and computes the compressed
   hash, extracted fingerprint and byte totals. Independently review changes
   to upstream archives before accepting the generated assets/voices.json.
   Never accept a changed checksum as a routine retry.
3. New presets need matching native row verification and a unique stable name.
   New languages need a tested normalization and routing policy plus localized
   samples. New model families require their own native configuration, tests
   and explicit compatibility handling before adding any UI entries.
4. For an upgrade retain the previous trusted entry after the newer one with
   the same package ID. The newest entry is first. Selection migration matches
   the original speaker by name after successful installation. A failed install
   leaves the old directory intact. Check for updates compares only against
   the locally trusted catalogue. There is no remote metadata fetch.
   VoiceCatalogue accepts an optional signed envelope with Base64 payload and
   signature. The decoded UTF-8 JSON holds a monotonic sequence and packs.
   Verification uses SHA256withECDSA and the publisher-supplied X.509 public
   key in assets/voice_catalogue_key.der. No such key ships today. Missing
   trust material disables imports. A future transport must pass the complete
   envelope to accept on a background thread. Only verified data replaces the
   last successful import. Test signing, rotation and replay before activation.
5. Stage the generated archives in the emulator app's cache/voice-fixtures
   via adb push to /data/local/tmp followed by run-as com.axeon.flowmessage cp.
   Run `gradlew assembleDebug assembleDebugAndroidTest testDebugUnitTest lintDebug -PtargetAbi=x86_64`.
   Install both debug APKs and run
   `adb -s SERIAL shell am instrument -w -e class com.flowmessage.voice.NeuralVoiceTest com.axeon.flowmessage.test/androidx.test.runner.AndroidJUnitRunner`.
   Check that the test ran, since missing fixtures skip it. Review non-silence,
   timing, speaker identity and actual pronunciation before allowing a candidate.
6. The family allowlist is in voice/VoicePacks.kt. Remove incompatible IDs
   from the generator and regenerate the catalogue. Check the selected-voice reset, device memory,
   ABI and speed thresholds before expanding the supported set. For release
   size measurements run `gradlew assembleRelease -PflowSplitAbis=true -PinternalVoiceEvaluation=true`
   and `python tools/voice_size.py`. Keep evaluation APKs private.

## Measurements on 19 December 2026

### Expanded catalogue and audio investigation

Medium_Phone_API_37.0 exercised all 11 Piper conversions (190.587 seconds)
and the five Kokoro presets plus Nabra (113.925 seconds). These times include
archive processing. These tests check that the models produce non-silent PCM
and complete playback. They cannot grade pronunciation. The catalogue now
contains 16 downloadable packages and 41 package-specific speaker choices.

On Mini Rosie, the fixed 227-character test split into 47, 103 and 77 character
phrases. At 1× and 1.5× all submitted frames played, but Android reported two
underruns and one empty boundary per run. The longer second phrase took more
time to synthesize than the first phrase took to play. A previous version
also split words at arbitrary offsets and closed the audio device between
chunks. Closing a chat or preview could stop speech owned by another screen.

The first continuity fix buffered up to two initial phrases, overlapped synthesis with
playback and fed a short silent tail while checking the playback head. It
kept the original sample rate. The same test reported zero empty boundaries
and zero underruns at both rates. At 1×, 309,440 content frames were submitted
and 309,536 frames played including the guard. At 1.5× the counts were 309,471
and 309,993. Initial buffering increases time to first speech. On this emulator
it could take about nine seconds for a cold long utterance.

For the fixed preview, Rosie's original peak was 0.605 with zero overloaded
samples. The selected 1.12 native baseline reduced the clip from 86,130 to
77,134 frames at 24 kHz. The speed control applies independently using Android
pitch-preserving playback. This measurement does not rule out distortion in
other voices, on a particular output route or under sustained CPU load.

To repeat the controller, buffer and waveform tests, install Mini and select
Rosie, then run `adb -s SERIAL shell am instrument -w -e class com.flowmessage.voice.VoicePlaybackTest com.axeon.flowmessage.test/androidx.test.runner.AndroidJUnitRunner`.
The waveform test only exports fixed synthetic samples when explicitly run
with `-e sample yes`. No incoming audio is written. Test all languages with
native speakers before treating their speech quality as approved.

### Startup and continuity checks

See [the current latency report](VOICE_LATENCY.md) for the profileable build,
before and after measurements, callback boundaries and remaining limitations.
The current player starts on the first usable buffer. It no longer waits
for up to four phrases or six seconds. The selected model stays resident
for two to three idle minutes, subject to memory pressure and voice changes.

### Earlier adaptive player measurements

On Medium_Phone_API_37.0 the 227-character test produced phrases of
47, 47, 55, 51 and 25 characters. At 1×, loading took 708 ms and first render
took 1,710 ms. Playback started at 2,431 ms with 305,213 frames submitted
and 305,728 played including tail silence. At 1.5× with the model loaded,
playback started at 2,185 ms with 305,275 submitted and 305,917 played.
Both had zero underruns and zero empty boundaries. The four playback tests
also checked cancellation before output, fixed waveform levels and controller
completion at all four speeds. Add `-e maxStartMs 6000` to the instrumentation
command above to enforce the startup budget on this emulator.

The initial adaptive build played each of the 41 speaker presets across all
16 archives in one process. Each preset played two copies of its localized
preview at 1×. All drains passed in 653.954 seconds including extraction.
Peak sampled process PSS was 632,787 KiB during instrumentation, sampled
roughly every four seconds, including the app and test harness. Build load
varied over the run. Piper started in 824–1,602 ms, Nabra in 2,196 ms and
Kitten in 1,019–7,889 ms. Kokoro took 6,232–8,238 ms, prompting a refinement
to estimate the time deficit at each boundary instead of always waiting for
the second render on slower voices.

On the revised player, all five Kokoro rows started in 4,408–6,137 ms.
Kitten Nano row zero started in 1,768 ms without a concurrent release build.
All six repeated tests drained with zero underruns and zero empty boundaries.
The other 35 presets were covered by the preceding sweep.

For synthetic incoming English SMS with Mini Rosie, injection to 24 kHz
track creation was 7.59 seconds while launching the app and 2.46 seconds
with a loaded voice. Android reported 147 skipped frames during launch.
With the app already open but the model unloaded, startup was 4.65 seconds.
All three tracks played for about 17 seconds. These timestamps measure software
playback, not speaker output. The earlier focus-to-track interval below is
no longer comparable because focus now starts just before output.

### Earlier automatic SMS check

On the Android 17 x86_64 emulator, a fresh synthetic incoming SMS triggered
one 24 kHz track. Audio focus preceded track startup by 13.4 seconds during
parallel builds. The track played for 16.7 seconds before focus was released.
The extra buffering trades startup time for continuity. Repeat cold timing
on idle hardware before setting a latency target. All three playback tests
and 158 JVM tests passed.

Unsigned adaptive internal R8 builds with the expanded catalogue, in bytes

| ABI | APK | Compressed neural libraries |
| --- | ---: | ---: |
| arm64-v8a | 33,554,642 | 11,375,787 |
| armeabi-v7a | 31,846,360 | 10,452,627 |
| x86 | 36,033,992 | 13,382,818 |
| x86_64 | 35,859,967 | 13,362,644 |
| Universal | 91,122,764 | 48,573,876 |

### Earlier baseline and inventory

The [candidate inventory](tools/voice_candidates.csv) contains final HTTP
Content-Length values for 42 Piper candidates plus Kokoro, Nabra and Supertonic.
All 45 returned HTTP 200 on HEAD after redirects from
`https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/<id>.tar.bz2`.
These are network probes only. They do not qualify any archive for installation.

Initial Kitten-only unsigned R8 release APKs, bytes. Before and after use the same ABI split option.
After includes the internal evaluation flag. Native counts are compressed bytes
for the added JNI and ONNX Runtime libraries.

| Target | Before | After | Added native |
|---|---:|---:|---:|
| armeabi-v7a | 21,056,619 | 31,825,956 | 10,452,627 |
| arm64-v8a | 21,841,749 | 33,534,238 | 11,375,787 |
| x86 | 22,314,091 | 36,013,588 | 13,382,818 |
| x86_64 | 22,160,228 | 35,839,563 | 13,362,644 |
| Universal | 42,210,959 | 91,102,360 | 48,573,876 |

Compressed DEX grew from 3,896,713 to 4,020,727 bytes. The compressed catalogue
is 4,178 bytes. The C and C++ wrapper libraries are excluded. The JNI library
links directly to ONNX Runtime. All four ABIs showed minimum ELF PT_LOAD
alignment 16,384 bytes. Only x86_64 on API 37, 4 KB pages, was exercised.
The current memory guard excludes 32-bit processes and low-RAM devices.

On Medium_Phone_API_37.0, two real concurrent downloads installed Nano and
Micro. A later Mini search and download paused with 5.1 MB on disk, resumed,
and exposed eight presets. Previewing Mini Bella created an AudioTrack and
released focus while leaving Nano Bruno selected. ARTEMIS hierarchy inspection confirmed receipt of a synthetic English
message. No playback was observed for this longer message. For a second
synthetic “Hello” SMS, the selected Nano voice survived restart. Audio focus
request to 24 kHz track creation was 2,459 ms and track release followed
about 5,240 ms later. A post-playback dumpsys snapshot showed 333,095 KB total
PSS, 23,000 KB Java heap PSS and 155,556 KB native heap PSS for the entire app.
This is a sample, not a peak or incremental memory estimate.

Airplane-mode instrumentation ran all three archives in one process on the
Android 17 emulator in 74.353 seconds, including hash checks and extraction.
Values in milliseconds. The first measurement covers load, “Hello” synthesis,
non-silence check and release. The other columns cover synthesis and playback
of “Hello, this is a test.” with speakers 0 through 3 respectively. The first
playback includes a reload. Different speakers make direct rate comparisons
unreliable. These are single samples.

| Model | Load + check | 0.75× | 1× | 1.25× | 1.5× |
|---|---:|---:|---:|---:|---:|
| Nano INT8 | 1,338 | 4,140 | 4,101 | 2,440 | 2,349 |
| Micro | 1,083 | 4,328 | 4,100 | 2,337 | 2,334 |
| Mini | 1,306 | 4,677 | 4,508 | 2,650 | 2,672 |

Remaining release checks include language detection without Play Services,
pronunciation and speaker quality, model changes during playback, reboot and
failure recovery, rollback, corrupt and malicious archive tests, focus and
Bluetooth changes, background restrictions, UI modes and layouts, older
Android and vendor devices, 16 KB hardware, MMS and sending regressions.
Measure time to audible output, real-time factor, peak heap, CPU, battery and
frame times independently. Playback timing alone cannot establish audio quality.
