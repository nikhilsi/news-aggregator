#!/bin/bash
# Runs the UI tests (app/src/androidTest) on the emulator android/scripts/emulator.sh started, never on a phone.
#   android/scripts/emulator.sh start cn-api37-pixel8a
#   android/scripts/ui-tests.sh             all tests
#   android/scripts/ui-tests.sh TodayTest   one class
# It checks the result files as well as Gradle's exit code: the test engine once said BUILD SUCCESSFUL after
# running nothing (GitaVani, Dec 8, 2026). Exits 1 unless at least one test ran, none failed and Gradle agrees.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)/ClearNews"
SDK="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
export ANDROID_HOME="$SDK" ANDROID_SERIAL=emulator-5578
export JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home}"
ADB=("$SDK/platform-tools/adb" -s "$ANDROID_SERIAL")
RESULTS="$ROOT/app/build/outputs/androidTest-results/connected/debug"

if [[ "$("${ADB[@]}" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" != "1" ]]; then
  echo "no booted emulator at $ANDROID_SERIAL; run android/scripts/emulator.sh start <avd> first"
  exit 1
fi
if [[ "$("${ADB[@]}" emu avd name 2>/dev/null | head -1 | tr -d '\r')" != cn-* ]]; then
  echo "$ANDROID_SERIAL is not one of ClearNews's emulators"
  exit 1
fi
"${ADB[@]}" uninstall com.omspark.clearnews.debug >/dev/null 2>&1 || true
"${ADB[@]}" uninstall com.omspark.clearnews.debug.test >/dev/null 2>&1 || true
rm -rf "${RESULTS:?}"

filter=()
[[ -n "${1:-}" ]] && filter=("-Pandroid.testInstrumentationRunnerArguments.class=com.omspark.clearnews.$1")
log="${TMPDIR:-/tmp}/clearnews-ui-tests.log"
(cd "$ROOT" && ./gradlew connectedDebugAndroidTest ${filter[@]+"${filter[@]}"} --console=plain > "$log" 2>&1) && built=0 || built=$?

python3 -I - "$RESULTS" "$log" "$built" <<'PY'
import sys, glob, xml.etree.ElementTree as ET
files = glob.glob(sys.argv[1] + "/*.xml")
if not files:
    print("no test results; see " + sys.argv[2])
    sys.exit(1)
ran = failed = skipped = 0
for f in files:
    for case in ET.parse(f).getroot().iter("testcase"):
        name = case.get("classname").split(".")[-1] + "." + case.get("name")
        problem = case.find("failure")
        if problem is None:
            problem = case.find("error")
        if case.find("skipped") is not None:
            skipped += 1
            print("  skip " + name)
            continue
        ran += 1
        if problem is not None:
            failed += 1
            print("  FAIL " + name + ": " + (problem.text or "no message").strip().split("\n")[0][:300])
        else:
            print("  ok   " + name)
print("%d ran, %d failed, %d skipped" % (ran, failed, skipped))
if sys.argv[3] != "0" and not failed:
    print("Gradle failed although no test did: the run may be incomplete. See " + sys.argv[2])
    sys.exit(1)
sys.exit(1 if ran == 0 or failed else 0)
PY
