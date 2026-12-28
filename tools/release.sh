#!/bin/bash
# Builds the next release, and with --publish sends it to every phone and Mac that has the app.
#
#   tools/release.sh             builds and signs questline.apk and Questline.zip, and publishes nothing
#   tools/release.sh --publish   also puts them on GitHub. The devices install them within hours
#
# Every release needs the same two keys. With other ones, no device can update any more.
set -euo pipefail
cd "$(dirname "$0")/.."

REPO=ezio4518/questline
KEYSTORE=${QUESTLINE_KEYSTORE:-$HOME/.android/debug.keystore}
export QUESTLINE_KEY_PASSWORD=${QUESTLINE_KEY_PASSWORD:-android}
SIGNER=233a3a7af8af0e2aa1cbc8ef23a370121bd39332
OUT=build/release

stop() { echo "$1" >&2; exit 1; }

[ -f androidApp/google-services.json ] || stop "androidApp/google-services.json is missing, so crashes would not be reported."
[ -f "$KEYSTORE" ] || stop "There is no key at $KEYSTORE."
[ -f "${QUESTLINE_MAC_KEY:-$HOME/.android/questline-mac.p12}" ] || stop "There is no key for the Mac app."
[ -z "$(git status --porcelain)" ] || stop "Commit your changes first."
if [ "${1:-}" = --publish ]; then
    git fetch -q origin main
    [ "$(git rev-parse HEAD)" = "$(git rev-parse origin/main)" ] || stop "Only the newest main can be published."
fi

GH_TOKEN=$(gh auth token --user "${REPO%%/*}")
export GH_TOKEN
last=$(gh release list -R "$REPO" --limit 100 --json tagName --jq '[.[].tagName | ltrimstr("v") | tonumber] | max // 1')
next=$((last + 1))

./gradlew :androidApp:assembleRelease -Prelease="$next" -PsendMapping

tools=$(ls -d "${ANDROID_HOME:-$HOME/Library/Android/sdk}"/build-tools/* | sort -V | tail -1)
rm -rf "$OUT" && mkdir -p "$OUT"
"$tools/zipalign" 4 androidApp/build/outputs/apk/release/androidApp-release-unsigned.apk "$OUT/questline.apk"
"$tools/apksigner" sign --ks "$KEYSTORE" --ks-pass env:QUESTLINE_KEY_PASSWORD "$OUT/questline.apk"
"$tools/apksigner" verify --print-certs "$OUT/questline.apk" | grep -q "SHA-1 digest: $SIGNER" ||
    stop "This is not the key of the earlier releases."

./gradlew :macApp:layOutApp -Prelease="$next"
tools/sign-mac.sh macApp/build/Questline.app
ditto -c -k --keepParent macApp/build/Questline.app "$OUT/Questline.zip"

echo "$next" > "$OUT/version.txt"
echo "Built version $next: $OUT/questline.apk and $OUT/Questline.zip"

if [ "${1:-}" = --publish ]; then
    gh release create "v$next" "$OUT/questline.apk" "$OUT/Questline.zip" "$OUT/version.txt" -R "$REPO" \
        --target "$(git rev-parse HEAD)" --title "Questline 1.0.$next" --generate-notes
fi
