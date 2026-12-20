#requires -Version 7.2
[CmdletBinding()]
param([switch]$Offline)
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot
$cache = Join-Path $root '.release-prep/optimizer-cache'
$stamp = Get-Date -Format 'yyyyMMdd-HHmmss-fff'
$stage = (New-Item -ItemType Directory "$root/.release-prep/build-$stamp").FullName
$project = "$stage/android"
$keys = Join-Path $env:LOCALAPPDATA 'Axeon/Signing/com.axeon.flowmessage'
$sdk = Join-Path $env:ANDROID_HOME 'build-tools/36.0.0'
$sevenZip = Join-Path $env:ProgramFiles '7-Zip/7z.exe'
foreach ($file in @($sevenZip,"$sdk/aapt2.exe","$sdk/zipalign.exe","$sdk/apksigner.bat","$sdk/aapt.exe","$keys/release.p12","$keys/password.dpapi")){
    if (!(Test-Path -LiteralPath $file)) { throw "Missing $file" }
}
$python = uv python find --offline 3.14
if ($LASTEXITCODE) { throw 'Install Python 3.14 with uv python install 3.14' }
New-Item -ItemType Directory -Force $cache | Out-Null
if (!(Test-Path "$cache/deps/zopfli-0.4.3.dist-info")) {
    if ($Offline) { throw 'Run once without -Offline to cache Zopfli.' }
    uv pip install --python $python --target "$cache/deps" --only-binary :all: zopfli==0.4.3
    if ($LASTEXITCODE) { throw 'Could not install Zopfli' }
}
# Stage the working tree, including the local fonts but excluding keys and build products.
Copy-Item "$root/CHANGELOG.md","$root/PRIVACY.md","$root/THIRD_PARTY_NOTICES.md" $stage
robocopy "$root/android" $project /E /XD .gradle .kotlin build graphify-out /XF *.keystore *.p12 *.jks /NFL /NDL /NJH /NJS | Out-Null
if ($LASTEXITCODE -ge 8) { throw 'Staging failed' }
# Use the same debug certificate as the workspace builds on the QA emulators.
$debugStore = "$root/android/app/debug.keystore"
if (Test-Path -LiteralPath $debugStore) {
    Copy-Item -LiteralPath $debugStore -Destination "$project/app/debug.keystore"
}
foreach ($font in 'SF-Pro-Regular.otf','SF-Pro-Bold.otf','MiSans-Regular.ttf','MiSans-Bold.ttf','MiSans-Semibold.ttf','DotMatrix-Regular.ttf') {
    if (!(Test-Path "$project/app/src/main/assets/fonts/$font")) { throw "Restore local font $font before building" }
}
$aar = "$root/android/app/build/voices/sherpa-static.aar"
if (Test-Path $aar) {
    New-Item -ItemType Directory "$project/app/build/voices" | Out-Null
    Copy-Item $aar "$project/app/build/voices"
}
Push-Location $project
try {
    $testFlags = @('testDebugUnitTest','assembleDebug','assembleDebugAndroidTest','-PtargetAbi=x86_64','--console=plain')
    if ($Offline) { $testFlags += '--offline' }
    & .\gradlew.bat @testFlags *> "$stage/wallpaper-gradle.log"
    if ($LASTEXITCODE) { throw "Wallpaper test build failed. See $stage/wallpaper-gradle.log" }
    & $python "$PSScriptRoot/check_wallpaper.py" "$project/app/build/outputs/apk"
    if ($LASTEXITCODE) { throw 'Wallpaper regression check failed. Release build stopped.' }
    $flags = @('assembleRelease','-PflowSplitAbis=true','-PflowDistribution=github','-PinternalVoiceEvaluation=true','-Pandroid.enableMinifyInReleaseBuilds=true','-Pandroid.enableShrinkResourcesInReleaseBuilds=true','--console=plain')
    if ($Offline) { $flags += '--offline' }
    & .\gradlew.bat @flags *> "$stage/gradle.log"
    if ($LASTEXITCODE) { throw "Gradle failed. See $stage/gradle.log" }
} finally { Pop-Location }
$folder = "$project/app/build/outputs/apk/release"
$metadata = Get-Content -Raw "$folder/output-metadata.json" | ConvertFrom-Json
$version = $metadata.elements[0].versionName
$code = $metadata.elements[0].versionCode
if ($version -notmatch '^[0-9][0-9a-zA-Z._-]*$' -or $metadata.applicationId -ne 'com.axeon.flowmessage') { throw 'Unexpected package or version' }
$changelog = Get-Content -Raw "$stage/CHANGELOG.md"
$section = [regex]::Match($changelog, '(?ms)^## '+[regex]::Escape($version)+'\r?$.*?(?=^## |\z)')
if (!$section.Success) { throw "Add ## $version to CHANGELOG.md" }
& $python -I "$PSScriptRoot/optimize_apks.py" $stage $cache $sevenZip
if ($LASTEXITCODE) { throw 'Compression failed' }
$signer=Join-Path $sdk 'apksigner.bat'
$align=Join-Path $sdk 'zipalign.exe'
$aapt=Join-Path $sdk 'aapt.exe'
$signerOptions = @('-JXms32m', '-JXmx256m', '-JXX:+UseSerialGC')
$certificate = "Signer #1 certificate SHA-256 digest: 649427e3dc53ad7e505d7f0524e913bf8663791ece76fc43646c37509eed42d8"
$secret = Get-Content -LiteralPath "$keys/password.dpapi" | ConvertTo-SecureString
$env:AXEON_KEY_PASSWORD = [System.Net.NetworkCredential]::new('', $secret).Password
try {
    $folder = Join-Path $project 'app/build/outputs/apk/release'
    $metadata = Get-Content -Raw -LiteralPath (Join-Path $folder 'output-metadata.json') | ConvertFrom-Json
    $targets = [ordered]@{
        'arm64-v8a' = @('arm64-v8a')
        'armeabi-v7a' = @('armeabi-v7a')
        'universal' = @('arm64-v8a', 'armeabi-v7a', 'x86', 'x86_64')
    }
    $signed = Join-Path $stage 'signed'
    [IO.Directory]::CreateDirectory($signed) | Out-Null
    foreach ($abi in $targets.Keys) {
        $element = @($metadata.elements | Where-Object {
            if ($abi -eq 'universal') { $_.filters.Count -eq 0 }
            else { $_.filters.value -contains $abi }
        })
        if ($element.Count -ne 1 -or $element[0].versionCode -ne $code -or $element[0].versionName -ne $version) { throw "Unexpected Gradle output for $abi" }
        $source = Join-Path $folder $element[0].outputFile
        $target = Join-Path $signed "Flow-Message-v$version-$abi.apk"
        $packed=Join-Path $stage "$abi-packed.apk"
        if(!(Test-Path $packed)){throw "Missing packed input"}
        $source=$packed
        if(Test-Path $target){throw 'Existing target'}
        & $signer @signerOptions sign --v4-signing-enabled false --v1-signing-enabled false --v2-signing-enabled true --ks "$keys/release.p12" --ks-key-alias messaging --ks-pass env:AXEON_KEY_PASSWORD --out $target $source
        if ($LASTEXITCODE) { throw "Signing failed for $abi" }
        $verification = & $signer @signerOptions verify --verbose --print-certs $target
        if ($LASTEXITCODE -or $verification -cnotcontains $certificate) { throw "Production certificate verification failed for $abi" }
        & $align -c -P 16 4 $target
        if ($LASTEXITCODE) { throw "Alignment verification failed for $abi" }
        $badging = & $aapt dump badging $target
        if ($LASTEXITCODE -or !($badging -match "^package: name='com\.axeon\.flowmessage' versionCode='$code' versionName='$([regex]::Escape($version))'") -or ($badging -match '^application-debuggable')) { throw "Invalid package metadata for $abi" }
        $native = ($badging | Where-Object { $_ -like 'native-code:*' }) -join ' '
        $actual = @([regex]::Matches($native, "'([^']+)'") | ForEach-Object { $_.Groups[1].Value })
        if (($actual -join ',') -cne ($targets[$abi] -join ',')) { throw "Unexpected ABI list for $abi ($native)" }
        Write-Output "Verified $target"
    }
} finally {Remove-Item Env:AXEON_KEY_PASSWORD -ErrorAction SilentlyContinue}





$universal = Get-Item "$signed/Flow-Message-v$version-universal.apk"
[ordered]@{
    schemaVersion=1
    versionName=$version
    versionCode=$code
    packageName=$metadata.applicationId
    minSdk=$metadata.minSdkVersionForDexing
    channel='stable'
    apkName=$universal.Name
    apkSize=$universal.Length
    sha256=(Get-FileHash $universal.FullName).Hash.ToLowerInvariant()
} | ConvertTo-Json | Set-Content "$signed/update.json" -Encoding utf8NoBOM
$checks = foreach ($apk in Get-ChildItem "$signed/*.apk" | Sort-Object Name) {
    "$((Get-FileHash $apk.FullName).Hash.ToLowerInvariant())  $($apk.Name)"
}
$checks | Set-Content "$signed/SHA256SUMS.txt" -Encoding utf8NoBOM
$section.Value.Trim().Replace("## $version","# Flow Message $version · GitHub") | Set-Content "$signed/CHANGELOG.md" -Encoding utf8NoBOM
$out = "$root/releases/v$version/$stamp"
New-Item -ItemType Directory $out | Out-Null
Copy-Item "$signed/*" $out
Write-Output "Release files saved in $out"
