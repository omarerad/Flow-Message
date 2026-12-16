# Releasing Flow Message

## Prepare an update

1. For a release that should update existing copies, increment `versionCode` and set `versionName` in `android/app/build.gradle.kts`. A first baseline GitHub release can use the current version. An existing installation with that same version code will already be up to date.
2. Move the relevant entries from **Unreleased** into a `## VERSION` heading in `CHANGELOG.md`. An optional ISO date can follow the version with a hyphen. This file supplies both the offline About page and release notes.
3. Use a clean checkout and JDK 25 with Android SDK Platform 36 and Build Tools 36.0.0. The default distribution is GitHub. Keep locally supplied font files and signing credentials outside the public checkout. Put the existing signing properties in your user-level Gradle configuration, as documented in [CONTRIBUTING.md](../CONTRIBUTING.md).
4. From the repository root on Windows, run:

```powershell
pwsh -File android/tools/prepare-release.ps1
```

For a release signed by your existing external signing procedure, provide the signed universal APK instead:

```powershell
pwsh -File android/tools/prepare-release.ps1 -SignedApk 'C:\path\to\signed-release.apk'
```

Use `-ExpectedSignerSha256` with the trusted certificate fingerprint from the previous production release to enforce signing continuity during preparation. The script verifies the APK signature, app ID, version, minimum SDK, distribution, and ABIs. The output is written to the ignored `android/app/build/prepared-release/vVERSION/` directory. The script performs local preparation only.

For GitHub device-specific APKs, run `android/gradlew.bat -p android -PflowSplitAbis=true assembleRelease` from the repository root. Sign the ARMv7, ARM64, and universal outputs with the same production key and verify their ABIs before upload. Pass the signed universal APK to the preparation script with `-UniversalSuffix` so the updater metadata points to that asset. Keep the same version code across the three APKs for GitHub distribution. The first public 1.0.0 release uses version code 6 to preserve updates from earlier test builds.

## Publish the first and subsequent releases

1. Push the reviewed source and tag the commit used to build the signed APK. Replace the example tag with the version being released. Run these commands yourself from the repository root when ready.

```powershell
$tag = 'v1.0.0'
git push origin main
git tag -a $tag -m "Release $tag"
git push origin $tag
```

2. Open [GitHub Releases](https://github.com/omarerad/Flow-Message/releases) and create a release from that tag. Use the prepared `RELEASE_NOTES.md` as the release body, then attach the versioned APK, `update.json`, and `SHA256SUMS.txt`. The source ZIP and TAR that GitHub creates are source archives.
3. Publish the release as stable and mark it as latest. For preview releases, mark them explicitly as prereleases. The stable app ignores drafts and prereleases.
4. Install an older APK that already includes the inbox update card and uses the production signing key. Enable automatic checks and open the inbox to verify the card. Automatic checks run at most once per day. You can check manually from **Settings → About → Check for updates** and return to the inbox if the last check was recent. Verify download, the package installer prompt, and retention of sample settings. The same version should be reported as up to date. Test with synthetic conversations and notes.

For a faulty release, move the latest designation to a known-good compatible release or temporarily unpublish the faulty release. Users who already installed it will need a signed fix with a higher version code. Keep an offline backup of the signing key and access information. Reuse the same production key for compatible in-place updates.

## Distribution channels

The public repository and release endpoints are centralized in `android/app/src/main/java/com/flowmessage/update/UpdateRelease.kt`. A future Play build can use `android/gradlew -p android -PflowDistribution=play assembleRelease` from the repository root, or the corresponding `.bat` wrapper on Windows. This build omits the GitHub installer permission and provider and disables GitHub update checks. Google Play delivery and Play in-app updates would need their own integration. Moving between channels in place requires matching application IDs and compatible signing certificates, including the actual Play app-signing certificate.
