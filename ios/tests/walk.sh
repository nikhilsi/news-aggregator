#!/bin/bash
# Walks the iPhone app on a simulator with the live stories and checks the counts it makes (docs/analytics.md).
#   ios/tests/walk.sh                 on "CN iPhone 18 Pro"
#   ios/tests/walk.sh "CN iPad"       on another of ClearNews's simulators
# Nothing goes to Google Analytics: a test build writes its counts to a file.
set -euo pipefail
IOS="$(cd "$(dirname "$0")/.." && pwd)"
DEVICE="${1:-CN iPhone 18 Pro}"
[[ "$DEVICE" == "CN "* ]] || { echo "\"$DEVICE\" is not one of ClearNews's simulators (CN ...)"; exit 1; }
LOG="$IOS/build/walk.log"
mkdir -p "$IOS/build"
status=0
xcodebuild test -project "$IOS/ClearNews/ClearNews/ClearNews.xcodeproj" -scheme ClearNews \
  -destination "platform=iOS Simulator,name=$DEVICE" -parallel-testing-enabled NO -derivedDataPath "$IOS/build/walk" >"$LOG" 2>&1 || status=$?
grep -iE "error:|Test case .*(passed|failed)|\*\* TEST" "$LOG" | sort -u || true
exit "$status"
