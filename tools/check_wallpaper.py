"""Run the wallpaper release check on already-booted Android 11/12 emulators."""

import argparse
import re
import subprocess
from pathlib import Path


def adb(*args):
    return subprocess.check_output(["adb", *map(str, args)], text=True, timeout=180).strip()


def check(serial, api, apk_dir):
    def device(*args):
        return adb("-s", serial, *args)

    print(f"Checking wallpaper restart on API {api} ({serial})", flush=True)
    device("install", "-r", apk_dir / "debug/app-debug.apk")
    device("install", "-r", apk_dir / "androidTest/debug/app-debug-androidTest.apk")
    blur = device("shell", "settings", "get", "global", "disable_window_blurs")
    try:
        if api == 31:
            device("shell", "settings", "put", "global", "disable_window_blurs", "1")
        result = device(
            "shell", "am", "instrument", "-w", "-e", "class", "com.flowmessage.WallpaperRestartTest",
            "com.axeon.flowmessage.test/androidx.test.runner.AndroidJUnitRunner",
        )
        print(result, flush=True)
        if not re.search(r"^OK \(1 test\)$", result, re.MULTILINE):
            raise SystemExit(f"Wallpaper regression check failed on API {api}")
    finally:
        if api == 31:
            if blur == "null":
                device("shell", "settings", "delete", "global", "disable_window_blurs")
            else:
                device("shell", "settings", "put", "global", "disable_window_blurs", blur)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk_dir", type=Path)
    parser.add_argument("--api", type=int, choices=(30, 31), action="append")
    args = parser.parse_args()
    targets = {api: [] for api in args.api or (30, 31)}
    for serial in re.findall(r"^(emulator-\d+)\s+device\s*$", adb("devices"), re.MULTILINE):
        api = int(adb("-s", serial, "shell", "getprop", "ro.build.version.sdk"))
        if api in targets and adb("-s", serial, "shell", "getprop", "sys.boot_completed") == "1":
            targets[api].append(serial)
    for api, serials in targets.items():
        if len(serials) != 1:
            raise SystemExit(f"Boot exactly one API {api} emulator for the wallpaper release check")
    for api, (serial,) in targets.items():
        check(serial, api, args.apk_dir)


if __name__ == "__main__":
    main()
