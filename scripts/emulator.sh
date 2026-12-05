#!/usr/bin/env bash
# Installs the APK on a running emulator, lets the first launch fetch every feed,
# and saves screenshots plus the per-source results from logcat.
# Fails if the app crashes or the first refresh never finishes.
#
# Usage: scripts/emulator.sh path/to/newsfeed.apk out-dir
set -uo pipefail
APK=$1
OUT=$2
PKG=io.github.yojuna.newsfeed
mkdir -p "$OUT"
shot() { sleep 1; adb exec-out screencap -p >"$OUT/$1.png"; echo "saved $1.png"; }

sleep 20
adb shell input keyevent KEYCODE_HOME
adb install -r "$APK" || exit 1
adb logcat -c
adb shell am start -W -n "$PKG/.MainActivity"

# First launch refreshes on its own; wait for it to log that it finished.
FAILED=0
end=$((SECONDS + 90))
until adb logcat -d -s Newsfeed:I | grep -q "refresh done"; do
  if ((SECONDS > end)); then echo "::error::first refresh never finished"; FAILED=1; break; fi
  sleep 3
done
shot feed

# The type tabs sit under the app bar: All, News, Primary, Policy.
adb shell input tap 675 339
shot tab-primary
adb shell input tap 945 339
shot tab-policy
adb shell input tap 135 339

# Open the Sources screen through the status line, then scroll to the think tanks.
adb shell input tap 300 462
shot sources
for _ in 1 2 3 4 5 6 7 8 9 10; do adb shell input swipe 540 1800 540 400 300; done
shot sources-policy

adb logcat -d -s Newsfeed:I | tee "$OUT/sources.txt"
adb logcat -d >"$OUT/logcat.txt"
if ! adb shell pidof "$PKG" >/dev/null; then
  echo "::error::app is not running (crashed?)"
  grep -A20 "FATAL EXCEPTION" "$OUT/logcat.txt" | head -40
  FAILED=1
fi
exit $FAILED
