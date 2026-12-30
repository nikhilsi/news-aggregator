#!/bin/bash
# Takes the Google Play screenshots on the emulator android/scripts/emulator.sh started, with a clean status bar.
#   android/scripts/store-shots.sh <stories.json> <folder> [WxH density]
# The stories file is what StoreShots.kt reads. The size and density stand in for another device, such as a 7-inch
# tablet (1200x1920 320), and are put back after.
set -euo pipefail
stories="${1:?usage: store-shots.sh <stories.json> <folder> [WxH density]}"; out="${2:?a folder for the pictures}"
SDK="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
ADB=("$SDK/platform-tools/adb" -s emulator-5578)
HERE="$(cd "$(dirname "$0")" && pwd)"
[[ "$("${ADB[@]}" emu avd name 2>/dev/null | head -1 | tr -d '\r')" == cn-* ]] || { echo "not one of ClearNews's emulators"; exit 1; }
export ANDROID_HOME="$SDK" ANDROID_SERIAL=emulator-5578 JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home}"

demo() { "${ADB[@]}" shell am broadcast -a com.android.systemui.demo -e command "$@" >/dev/null; }
restore() {
  "${ADB[@]}" shell am broadcast -a com.android.systemui.demo -e command exit >/dev/null || true
  "${ADB[@]}" shell wm size reset || true
  "${ADB[@]}" shell wm density reset || true
}
trap restore EXIT
if [[ -n "${3:-}" ]]; then "${ADB[@]}" shell wm size "$3"; "${ADB[@]}" shell wm density "${4:?a density}"; sleep 3; fi
"${ADB[@]}" push "$stories" /data/local/tmp/store.json >/dev/null
"${ADB[@]}" shell chmod 644 /data/local/tmp/store.json
(cd "$HERE/../ClearNews" && ./gradlew installDebug installDebugAndroidTest --console=plain -q)
# The clean status bar doesn't hide other apps' notification icons on Android 17, so those are put off for an hour.
"${ADB[@]}" shell cmd notification list | tr -d '\r' | while read -r key; do
  [[ -n "$key" ]] && "${ADB[@]}" shell "cmd notification snooze --for 3600000 '$key'" </dev/null >/dev/null 2>&1 || true
done
"${ADB[@]}" shell settings put global sysui_demo_allowed 1
demo enter
demo clock -e hhmm 0941
demo battery -e level 100 -e plugged false
demo network -e wifi show -e level 4 -e fully true
demo network -e mobile hide
demo notifications -e visible false
"${ADB[@]}" shell am instrument -w -e class com.omspark.clearnews.StoreShots -e store true \
  com.omspark.clearnews.debug.test/androidx.test.runner.AndroidJUnitRunner | grep -E "OK|FAIL|Error|Exception" | head -5
mkdir -p "$out"
"${ADB[@]}" pull /sdcard/Android/data/com.omspark.clearnews.debug/files/store/. "$out" >/dev/null
ls "$out"
