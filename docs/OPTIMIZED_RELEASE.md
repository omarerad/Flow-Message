# Flow Message optimized Android releases

Run this from the project root on the Windows signing machine.

```powershell
pwsh -NoProfile -File .\tools\build-optimized.ps1
```

Use `-Offline` when Gradle, Sherpa and Zopfli are cached. For a new version, update versionName and versionCode in `android/app/build.gradle.kts` and add a matching version heading in `CHANGELOG.md`. The command builds the current working tree, including uncommitted changes. It installs debug test builds on the QA emulators and leaves publishing and tagging to the release operator.

## Inbox overflow over wallpaper

The approved reference is the translucent Android 12 panel from the left side of the original comparison. The tinted panel must let the blurred wallpaper show through after its opening animation settles. Android 11 uses the same treatment over its software-rendered wallpaper. The opaque panel in the right side of the comparison was the regression.

Keep the release-gated `WallpaperRestartTest` on Android 11 and 12. It checks for visible wallpaper through the settled overflow panel, and verifies that toggling Wallpaper background starts a fresh activity and returns to Appearance.

## Output

Each run writes three signed APKs, SHA256SUMS.txt, CHANGELOG.md and update.json under `releases/v<version>/<timestamp>/`. Use arm64-v8a for the Redmi Note 8 Pro. The universal APK covers ARM and x86, including 64-bit targets. The stable update metadata points to that fallback. Preserve existing versions and compare checksums before distributing a rebuild.

The original 1.4.0 build installed on the Redmi is in `releases/v1.4.0/final/`. The APKs and caches stay local. Check `android/VOICES.md` for pending public distribution review before publishing.

## Local setup

- PowerShell 7.2+, uv, Python 3.14, 7-Zip in Program Files, Android SDK build-tools 36.0.0, ANDROID_HOME and the project's JAVA_HOME. The first online build populates the local Zopfli 0.4.3 cache.
- Have one booted x86_64 QA emulator for each of API 30 and API 31. The release build checks the visible wallpaper, the return to Appearance, wallpaper dithering, and the wallpaper visible through the tinted inbox overflow panel. The API 31 check disables window blur during the test and restores the setting afterward.
- Keep the production keystore and DPAPI-protected password in the existing Windows user signing directory under LocalAppData/Axeon/Signing/com.axeon.flowmessage. Never put signing secrets in Git. The script pins the expected production certificate.
- Keep SF Pro, MiSans and DotMatrix in android/app/src/main/assets/fonts. These local files are Git-ignored. A fresh clone needs those files restored from an authorized local source.
- An initial online build resolves XZ for Java 1.10 and the pinned Sherpa 1.13.3 static Android AAR. For offline staging, run `android/gradlew.bat -p android :app:verifySherpa` online once to populate `android/app/build/voices/sherpa-static.aar`. The x86 split still needs libonnxruntime.so. ARM32, ARM64 and x86-64 link it into libsherpa-onnx-jni.so.

## What runs

Gradle packs each bundled font independently with lossless XZ. The digest in the asset name identifies the original file. The optimizer checks the decoded bytes against the local source. Android caches the decoded fonts in the app cache (about 11 MB for all 13 files) and rebuilds them after eviction. Compare installed storage separately from APK size.

The wrapper stages a fresh Android tree under .release-prep, runs Gradle with R8, resource shrinking, ABI splits and voice support, then calls optimize_apks.py. AAPT2 filters unused dependency translations based on locales_config.xml. The packer compares original, 7-Zip, zlib and Zopfli streams where applicable, verifies decompressed contents and aligns the APKs. The wrapper then signs and checks the package, version, architecture, release flags, alignment and certificate.

The first run with 15 Zopfli iterations can take several minutes. The packer processes each distinct DEFLATE entry in the universal APK once, including DEX, and reuses matching streams across splits. It also considers older five-iteration streams when cached. Keep the cache for repeat builds and compare hashes before distribution.

Each stage contains gradle.log and the R8 mapping under android/app/build/outputs/mapping/release. Retain the mapping for crash diagnosis. The optimizer-cache holds reusable local dependencies and compressed streams keyed by content. Generated files can be large.
