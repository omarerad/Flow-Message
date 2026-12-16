param(
    [string]$SignedApk,
    [string]$ExpectedSignerSha256,
    [switch]$UniversalSuffix,
    [string]$OutputDirectory = 'app/build/prepared-release'
)

$ErrorActionPreference = 'Stop'
$project = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$repository = Split-Path -Parent $project
if ($SignedApk) { $SignedApk = (Resolve-Path -LiteralPath $SignedApk).Path }
if (-not $env:ANDROID_HOME) { throw 'Set ANDROID_HOME to your Android SDK directory.' }
$tools = Join-Path $env:ANDROID_HOME 'build-tools/36.0.0'
$aapt = Join-Path $tools 'aapt.exe'
$apksigner = Join-Path $tools 'apksigner.bat'
$previousBuildCommit = $env:FLOW_BUILD_COMMIT
if (!(Test-Path -LiteralPath $aapt) -or !(Test-Path -LiteralPath $apksigner)) {
    throw 'Install Android SDK Build Tools 36.0.0.'
}

Push-Location $project
try {
    $config = Get-Content -Raw -LiteralPath (Join-Path $project 'app/build.gradle.kts')
    $expectedPackage = [regex]::Match($config, '\bapplicationId\s*=\s*"([^"]+)"').Groups[1].Value
    $expectedName = [regex]::Match($config, '\bversionName\s*=\s*"([^"]+)"').Groups[1].Value
    $expectedCode = [regex]::Match($config, '\bversionCode\s*=\s*(\d+)').Groups[1].Value
    $minimum = [regex]::Match($config, '\bminSdk\s*=\s*(\d+)').Groups[1].Value
    if (!$expectedPackage -or !$expectedName -or !$expectedCode -or !$minimum) {
        throw 'Could not read version, package, and minimum SDK from app/build.gradle.kts.'
    }
    if ($expectedName -notmatch '^[A-Za-z0-9][A-Za-z0-9._-]{0,79}$') {
        throw 'Use a version name suitable for a Git tag and release filename.'
    }

    if (!$SignedApk) {
        $workingChanges = git -C $repository status --porcelain 2>$null
        $env:FLOW_BUILD_COMMIT = ''
        if ($LASTEXITCODE -eq 0 -and !$workingChanges) {
            $env:FLOW_BUILD_COMMIT = (git -C $repository rev-parse --short HEAD 2>$null)
        }
        & .\gradlew.bat assembleRelease '-PflowDistribution=github'
        if ($LASTEXITCODE) { throw 'Gradle could not build the release APK.' }
        $apkFolder = Join-Path $project 'app/build/outputs/apk/release'
        $outputs = Get-Content -Raw -LiteralPath (Join-Path $apkFolder 'output-metadata.json') | ConvertFrom-Json
        if (@($outputs.elements).Count -ne 1) { throw 'Expected one universal release APK.' }
        $SignedApk = Join-Path $apkFolder $outputs.elements[0].outputFile
    }

    $signing = & $apksigner verify --verbose --print-certs $SignedApk
    if ($LASTEXITCODE) { throw 'APK signature verification failed. Provide an APK signed with the production key.' }
    $digestLines = @($signing | Where-Object { $_ -match '^Signer #\d+ certificate SHA-256 digest: [a-fA-F0-9]{64}$' })
    if ($digestLines.Count -ne 1) { throw 'Expected one production signing certificate.' }
    $signer = ($digestLines[0] -split ': ', 2)[1].ToLowerInvariant()
    if ($ExpectedSignerSha256 -and $signer -ne ($ExpectedSignerSha256 -replace ':','').ToLowerInvariant()) {
        throw 'APK does not use the expected signing certificate.'
    }
    $badging = & $aapt dump badging $SignedApk
    if ($LASTEXITCODE) { throw 'Could not read signed APK metadata.' }
    $packageInfo = $badging | Where-Object { $_ -like 'package:*' } | Select-Object -First 1
    $package = [regex]::Match($packageInfo, "name='([^']+)'").Groups[1].Value
    $versionCode = [regex]::Match($packageInfo, "versionCode='(\d+)'").Groups[1].Value
    $versionName = [regex]::Match($packageInfo, "versionName='([^']+)'").Groups[1].Value
    $apkMin = [regex]::Match(($badging -join "`n"), "sdkVersion:'(\d+)'").Groups[1].Value
    if ($package -ne $expectedPackage -or $versionCode -ne $expectedCode -or
        $versionName -cne $expectedName -or $apkMin -ne $minimum -or $badging -contains 'application-debuggable') {
        throw 'APK package, version, minimum SDK, or release type does not match the project.'
    }
    if (!($badging -match "uses-permission.*android.permission.REQUEST_INSTALL_PACKAGES")) {
        throw 'Expected the GitHub distribution APK with the update installer permission.'
    }
    $native = ($badging | Where-Object { $_ -like 'native-code:*' }) -join ' '
    if ($native -and @('arm64-v8a','armeabi-v7a','x86','x86_64').Where({ $native -notmatch "'$_'" }).Count) {
        throw 'APK does not include the universal Android ABI set.'
    }
    $zip = [IO.Compression.ZipFile]::OpenRead($SignedApk)
    try {
        if ($zip.Entries | Where-Object {
            $_.FullName -match '^assets/fonts/(SF-Pro-|MiSans|DotMatrix-)'
        }) { throw 'Local-only fonts are present. Build the distributable APK from a clean checkout.' }
    } finally { $zip.Dispose() }

    $changelog = Get-Content -Raw -LiteralPath (Join-Path $repository 'CHANGELOG.md')
    $escaped = [regex]::Escape($versionName)
    $section = [regex]::Match($changelog, "(?ms)^## (?:\[$escaped\]|$escaped)(?:[ \t]*[-–—][ \t]*[^\r\n]*)?[ \t]*\r?\n(.*?)(?=^## |\z)")
    if (!$section.Success -or !$section.Groups[1].Value.Trim()) {
        throw "Add a changelog section for $versionName before preparing a release."
    }
    $base = [IO.Path]::GetFullPath((Join-Path $project $OutputDirectory))
    $localBuild = [IO.Path]::GetFullPath((Join-Path $project 'app/build'))
    if (!$base.StartsWith($localBuild + [IO.Path]::DirectorySeparatorChar, [StringComparison]::OrdinalIgnoreCase)) {
        throw 'Keep release output under the ignored app/build directory.'
    }
    $out = Join-Path $base "v$versionName"
    if (Test-Path -LiteralPath $out) { throw "Output already exists at $out. Choose a new output directory for this run." }
    [IO.Directory]::CreateDirectory($out) | Out-Null
    $suffix = if ($UniversalSuffix) { '-universal' } else { '' }
    $apkName = "Flow-Message-v$versionName$suffix.apk"
    $target = Join-Path $out $apkName
    Copy-Item -LiteralPath $SignedApk -Destination $target
    $checksum = (Get-FileHash -LiteralPath $target -Algorithm SHA256).Hash.ToLowerInvariant()
    $size = (Get-Item -LiteralPath $target).Length
    $utf8 = [Text.UTF8Encoding]::new($false)
    $metadata = [ordered]@{
        schemaVersion = 1; versionName = $versionName; versionCode = [long]$versionCode
        packageName = $package; minSdk = [int]$apkMin; channel = 'stable'; apkName = $apkName
        apkSize = $size; sha256 = $checksum
    }
    [IO.File]::WriteAllText((Join-Path $out 'update.json'), ($metadata | ConvertTo-Json) + "`n", $utf8)
    [IO.File]::WriteAllText((Join-Path $out 'SHA256SUMS.txt'), "$checksum  $apkName`n", $utf8)
    [IO.File]::WriteAllText((Join-Path $out 'RELEASE_NOTES.md'), "## $versionName`n`n$($section.Groups[1].Value.Trim())`n", $utf8)
    Write-Output "Prepared $out"
    Write-Output "Verified signing certificate SHA-256 $signer"
} finally {
    $env:FLOW_BUILD_COMMIT = $previousBuildCommit
    Pop-Location
}
