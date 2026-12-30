#!/bin/bash
# Opens the last release and then the new one with the same files, in a home of their own. Fails when
# the new one ends by itself. An app that crashes at its start could never get a later update.
#
#   tools/try-mac.sh new.zip [last.zip]
set -euo pipefail

NEW=$1
LAST=${2:-}
WATCH=30
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
mkdir -p "$tmp/home/Library/Preferences" "$tmp/home/Library/Application Support"

try() {
    ditto -x -k "$1" "$tmp/app"
    CFFIXED_USER_HOME=$tmp/home HOME=$tmp/home "$tmp/app/Questline.app/Contents/MacOS/Questline" >"$tmp/log" 2>&1 &
    pid=$!
    sleep "$WATCH"
    if ! kill "$pid" 2>/dev/null; then
        cat "$tmp/log"
        echo "$1 doesn't stay open." >&2
        return 1
    fi
    wait "$pid" 2>/dev/null || true
    rm -rf "$tmp/app"
    echo "$1 stays open."
}

# A broken last release must not hold back the one that repairs it.
[ -z "$LAST" ] || try "$LAST" || echo "Going on without it." >&2
try "$NEW"
