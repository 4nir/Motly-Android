#!/usr/bin/env bash
# Installs the debug APK on the emulator, walks the app, and fails if any screen renders empty.
set -euo pipefail
mkdir -p screenshots
adb wait-for-device
adb shell settings put global window_animation_scale 0 || true
adb shell settings put global transition_animation_scale 0 || true
adb shell settings put global animator_duration_scale 0 || true

adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -W -n com.motly.scl/.MainActivity
sleep 8

SIZE=$(adb shell wm size | tr -d '\r' | awk -F' ' '{print $3}')
W=${SIZE%x*}; H=${SIZE#*x}
echo "screen ${W}x${H}"

tap_text() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || true
  adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1 || true
  local coords
  coords=$(python3 - "$1" <<'PY'
import re, sys
want = sys.argv[1]
try:
    xml = open('/tmp/ui.xml', encoding='utf-8', errors='ignore').read()
except Exception:
    xml = ''
for m in re.finditer(r'text="([^"]*)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml):
    if want in m.group(1):
        x1, y1, x2, y2 = map(int, m.groups()[1:])
        print((x1 + x2) // 2, (y1 + y2) // 2)
        break
PY
)
  if [ -z "${coords}" ]; then
    echo "WARN: text not found: $1"
    return 0
  fi
  adb shell input tap ${coords}
  sleep 2
}

shot() { adb exec-out screencap -p > "screenshots/$1.png"; }

shot 01-home
tap_text "بحث";    shot 02-search
tap_text "مكتبتي"; shot 03-library
tap_text "الإعدادات"; shot 04-settings
adb shell input keyevent 4; sleep 1

# start a track from the first list row, then open the expanded player from the mini player
adb shell input tap $((W / 2)) $((H * 35 / 100))
sleep 8
shot 05-playing
adb shell input tap $((W / 2)) $((H - 190))
sleep 3
shot 06-player
adb shell input keyevent 4; sleep 1

python3 - <<'PY'
import os, subprocess, sys

def stddev(path):
    for tool in ("convert", "magick"):
        try:
            out = subprocess.run([tool, path, "-colorspace", "Gray", "-format", "%[fx:standard_deviation]", "info:"],
                                 capture_output=True, text=True, timeout=60)
            if out.returncode == 0 and out.stdout.strip():
                return float(out.stdout.strip())
        except FileNotFoundError:
            continue
    return None

files = sorted(f for f in os.listdir("screenshots") if f.endswith(".png"))
bad = []
for f in files:
    p = os.path.join("screenshots", f)
    sd = stddev(p)
    size = os.path.getsize(p)
    print(f"{f}: stddev={sd} bytes={size}")
    if sd is not None and sd < 0.02:
        bad.append(f)
    if size < 8000:
        bad.append(f)
if not files:
    print("no screenshots captured")
    sys.exit(1)
if bad:
    print("EMPTY OR BLANK SCREENS: " + ", ".join(sorted(set(bad))))
    sys.exit(1)
print("all screens rendered content")
PY
