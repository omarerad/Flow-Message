# Run against an isolated emulator with debug Flow Message already selected as default SMS app.
param([Parameter(Mandatory)][ValidatePattern('^emulator-\d+$')][string]$Serial)
$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $true
Push-Location (Join-Path $PSScriptRoot '..')
try {
    $role = adb -s $Serial shell cmd role get-role-holders android.app.role.SMS
    if ($role -ne 'com.axeon.flowmessage') { throw 'Select Flow Message as the emulator default SMS app first.' }
    if ((adb -s $Serial reverse --list) -match 'tcp:8765 ') { throw 'Port 8765 is already reversed.' }
    python -B tools/test_mock_mmsc.py
    Push-Location android
    try {
        .\gradlew.bat -PtargetAbi=x86_64 :app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest
        adb -s $Serial install -r app/build/outputs/apk/debug/app-debug.apk
        adb -s $Serial install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
    } finally { Pop-Location }
    $server = Start-Process python -ArgumentList '-B','tools/mock_mmsc.py' -PassThru -WindowStyle Hidden
    try {
        if ($server.WaitForExit(1000)) { throw 'Loopback MMSC failed to start. Check port 8765.' }
        adb -s $Serial reverse tcp:8765 tcp:8765
        try {
            $report = adb -s $Serial shell am instrument -w -e mmsLab true -e class com.flowmessage.system.MmsLabTest com.axeon.flowmessage.test/androidx.test.runner.AndroidJUnitRunner
            $report
            if (!($report -match '^OK \(\d+ tests\)')) { throw 'MMS instrumentation did not pass.' }
        } finally { adb -s $Serial reverse --remove tcp:8765 }
    } finally { if (!$server.HasExited) { $server.Kill() } }
} finally { Pop-Location }
