#!/bin/bash
# Tests of the iPhone app's loading, topic sections and visit marks (#799, #501, #502).
#   ios/tests/run.sh
# Compiles the app's own files on the Mac with a stand-in for the server. No simulator, no network.
set -euo pipefail
IOS="$(cd "$(dirname "$0")/.." && pwd)"
APP="$IOS/ClearNews/ClearNews/ClearNews"
OUT="$IOS/build/tests"
mkdir -p "$OUT"
swiftc -swift-version 5 -default-isolation MainActor -o "$OUT/tests" \
  "$APP"/Models/*.swift "$APP"/Utilities/Constants.swift \
  "$APP"/Services/{APIClient,StoryAPI,ArticleService,CategoryService,TopicSections,Visits,Counts,HomeModel}.swift \
  "$IOS"/tests/main.swift
"$OUT/tests"
