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

# Scroll a little, then open the Sources screen through the status line.
adb shell input swipe 540 1600 540 700 400
shot feed-scrolled
adb shell input swipe 540 600 540 1800 100; sleep 1
adb shell input tap 300 336
shot sources

adb logcat -d -s Newsfeed:I | tee "$OUT/sources.txt"
adb logcat -d >"$OUT/logcat.txt"
if ! adb shell pidof "$PKG" >/dev/null; then
  echo "::error::app is not running (crashed?)"
  grep -A20 "FATAL EXCEPTION" "$OUT/logcat.txt" | head -40
  FAILED=1
fi
exit $FAILED
