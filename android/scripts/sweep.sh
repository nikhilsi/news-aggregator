#!/bin/bash
# A picture of every screen, light and dark, at normal and the largest text, on the running emulator.
#   android/scripts/sweep.sh <folder>
# Makes one sheet per theme and text size in the folder. Look at every one.
set -euo pipefail
OUT="${1:?usage: sweep.sh <folder>}"
ROOT="$(cd "$(dirname "$0")/.." && pwd)/ClearNews"
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Library/Android/sdk}" JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home}"
ADB=("$ANDROID_HOME/platform-tools/adb" -s emulator-5578)
APP=com.omspark.clearnews.debug
[[ "$("${ADB[@]}" emu avd name 2>/dev/null | head -1 | tr -d '\r')" == cn-* ]] || { echo "start a ClearNews emulator first"; exit 1; }
(cd "$ROOT" && ./gradlew assembleDebug assembleDebugAndroidTest -q --console=plain)
"${ADB[@]}" install -r "$ROOT/app/build/outputs/apk/debug/app-debug.apk" >/dev/null
"${ADB[@]}" install -r "$ROOT/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk" >/dev/null
"${ADB[@]}" shell am instrument -w -e class com.omspark.clearnews.Sweep -e sweep true $APP.test/androidx.test.runner.AndroidJUnitRunner | grep -E "OK|Error|Exception" || true
mkdir -p "$OUT"
"${ADB[@]}" pull "/sdcard/Android/data/$APP/files/sweep/." "$OUT" >/dev/null
for scale in 1.0 2.0; do for theme in light dark; do
  small=()
  for f in "$OUT/$scale-$theme-"*.png; do magick "$f" -resize x760 "${f%.png}.small.png"; small+=("${f%.png}.small.png"); done
  half=$(( (${#small[@]} + 1) / 2 ))
  magick \( "${small[@]:0:$half}" +append \) \( "${small[@]:$half}" +append \) -append "$OUT/sheet-$scale-$theme.png"
  rm "${small[@]}"
done; done
echo "$(ls "$OUT"/?.?-*.png | wc -l | tr -d ' ') pictures in $OUT"
