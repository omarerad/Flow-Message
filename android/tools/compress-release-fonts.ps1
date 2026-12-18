# Run after assembleRelease and before signing. Repack only the existing TTF entries.
param(
    [Parameter(Mandatory)] [string]$UnsignedApk,
    [Parameter(Mandatory)] [string]$OutputApk,
    [string]$SevenZip = "$env:ProgramFiles/7-Zip/7z.exe"
)
$ErrorActionPreference = 'Stop'
$source = (Resolve-Path -LiteralPath $UnsignedApk).Path
$output = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($OutputApk)
if ($source -notlike '*-unsigned.apk' -or (Test-Path -LiteralPath $output)) {
    throw 'Specify an unsigned Gradle APK and an unused output path.'
}
$align = Join-Path $env:ANDROID_HOME 'build-tools/36.0.0/zipalign.exe'
$work = New-Item -ItemType Directory -Path "$output.work"
$archive = Join-Path $work.FullName 'packed.zip'
Copy-Item -LiteralPath $source -Destination $archive
Push-Location $work.FullName
try {
    & $SevenZip x $archive 'assets/fonts/*.ttf' -bso0
    if ($LASTEXITCODE) { throw 'Could not extract fonts.' }
    # Force replacement even when the extracted timestamps match the archive.
    & $SevenZip u $archive 'assets/fonts/*.ttf' -up1q1r2x2y2z2w2 -mm=Deflate -mx9 -bso0
    if ($LASTEXITCODE) { throw 'Could not recompress fonts.' }
    & $align -P 16 4 $archive $output
    if ($LASTEXITCODE) { throw 'Could not align APK.' }
    $original = [IO.Compression.ZipFile]::OpenRead($source)
    $packed = [IO.Compression.ZipFile]::OpenRead($output)
    try {
        if ($original.Entries.Count -ne $packed.Entries.Count) { throw 'Entry count changed.' }
        foreach ($entry in $original.Entries) {
            $other = $packed.GetEntry($entry.FullName)
            if (!$other -or $entry.Length -ne $other.Length) { throw "Changed entry: $entry" }
            $before = $entry.Open()
            $after = $other.Open()
            try {
                if ((Get-FileHash -InputStream $before).Hash -ne (Get-FileHash -InputStream $after).Hash) {
                    throw "Content changed: $entry"
                }
            } finally { $before.Dispose(); $after.Dispose() }
        }
    } finally { $original.Dispose(); $packed.Dispose() }
    Write-Output "Verified $output"
} finally { Pop-Location }
