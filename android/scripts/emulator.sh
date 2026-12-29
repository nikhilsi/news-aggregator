#!/bin/bash
# Starts and stops one Android emulator for ClearNews's tests, with a PID file and a log, so none is left
# running by accident. Usage:
#   android/scripts/emulator.sh start <avd> [--window]   boots it (no window by default) and waits until Android is up
#   android/scripts/emulator.sh stop                     stops the one this script started
#   android/scripts/emulator.sh status
# It runs the emulator on its own port and talks only to that one (adb -s emulator-5578), never to a phone
# plugged in over USB or another emulator. Tests use: export ANDROID_SERIAL=emulator-5578
# ClearNews's emulators (Dec 2026): cn-api37-pixel8a (Android 17), cn-api26-pixel2 (Android 8),
# cn-api37-tablet (Pixel Tablet, resized to stand in for a foldable). Never use another app's (gv-, ab-, tg-, sv-).
set -euo pipefail

SDK="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
EMULATOR="$SDK/emulator/emulator"
PORT=5578
SERIAL="emulator-$PORT"
ADB=("$SDK/platform-tools/adb" -s "$SERIAL")
STATE_DIR="${TMPDIR:-/tmp}/clearnews-emulator"
PID_FILE="$STATE_DIR/emulator.pid"
LOG_FILE="$STATE_DIR/emulator.log"
mkdir -p "$STATE_DIR"

running_pid() {
  [[ -f "$PID_FILE" ]] || return 1
  local pid; pid=$(cat "$PID_FILE")
  # The number could have been reused by another program since.
  ps -o command= -p "$pid" 2>/dev/null | grep -q -- "-port $PORT" && echo "$pid"
}

case "${1:-}" in
  start)
    avd="${2:?usage: emulator.sh start <avd> [--window]}"
    if [[ "$avd" != cn-* ]]; then echo "only ClearNews's own emulators (cn-...)"; exit 2; fi
    if pid=$(running_pid); then echo "already running (pid $pid); stop it first"; exit 1; fi
    if "${ADB[@]}" get-state >/dev/null 2>&1; then echo "something else already runs as $SERIAL"; exit 1; fi
    window_flag=(-no-window)
    [[ "${3:-}" == "--window" ]] && window_flag=()
    nohup "$EMULATOR" -avd "$avd" -port "$PORT" ${window_flag[@]+"${window_flag[@]}"} -no-snapshot-save -no-boot-anim > "$LOG_FILE" 2>&1 &
    echo $! > "$PID_FILE"
    echo "started $avd as $SERIAL (pid $(cat "$PID_FILE")), log $LOG_FILE"
    # Up to 6 minutes for Android to finish booting. Stop early if the emulator process dies.
    for _ in $(seq 1 180); do
      if ! running_pid >/dev/null; then echo "the emulator stopped while starting; see $LOG_FILE"; rm -f "$PID_FILE"; exit 1; fi
      if [[ "$("${ADB[@]}" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" == "1" ]]; then
        echo "booted"; exit 0
      fi
      sleep 2
    done
    echo "did not finish booting in 6 minutes; see $LOG_FILE"; exit 1
    ;;
  stop)
    if pid=$(running_pid); then
      "${ADB[@]}" emu kill >/dev/null 2>&1 || true
      for _ in $(seq 1 30); do kill -0 "$pid" 2>/dev/null || break; sleep 1; done
      kill -0 "$pid" 2>/dev/null && kill "$pid"
      echo "stopped (pid $pid)"
    else
      echo "not running"
    fi
    rm -f "$PID_FILE"
    ;;
  status)
    if pid=$(running_pid); then echo "running as $SERIAL (pid $pid)"; else echo "not running"; fi
    ;;
  *)
    echo "usage: emulator.sh start <avd> [--window] | stop | status"; exit 2
    ;;
esac
