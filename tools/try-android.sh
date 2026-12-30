#!/bin/bash
# Installs a release over the last one on the connected phone or emulator, and opens both. Fails when
# the new one ends by itself. An app that crashes at its start could never get a later update.
#
#   tools/try-android.sh new.apk [last.apk]
set -euo pipefail

APP=io.github.ezio4518.questline
NEW=$1
LAST=${2:-}
WATCH=20

try() {
    adb install -r "$1"
    adb logcat -b crash -c
    adb shell am start -W -n "$APP/.MainActivity"
    sleep "$WATCH"
    crash=$(adb logcat -b crash -d)
    if ! adb shell pidof "$APP" >/dev/null || grep -q "$APP" <<<"$crash"; then
        echo "$crash"
        echo "$1 doesn't stay open." >&2
        return 1
    fi
    echo "$1 stays open."
}

# A broken last release must not hold back the one that repairs it.
[ -z "$LAST" ] || try "$LAST" || echo "Going on without it." >&2
try "$NEW"
