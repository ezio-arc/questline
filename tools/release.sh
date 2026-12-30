#!/bin/bash
# Builds the next release, and with --publish sends it to every phone and Mac that has the app.
#
#   tools/release.sh             builds and signs questline.apk and Questline.zip, to try them
#   tools/release.sh --publish   puts these same files on GitHub. The devices install them within hours
#
# Every release needs the same keys. With other ones, no device can update any more.
set -euo pipefail
cd "$(dirname "$0")/.."

REPO=ezio4518/questline
KEYSTORE=${QUESTLINE_KEYSTORE:-$HOME/.android/questline-release.keystore}
FIRST_KEYSTORE=${QUESTLINE_FIRST_KEYSTORE:-$HOME/.android/debug.keystore}
SIGNER=0a1e0c24712e2dd340bb360b0d06bc4cc7dd82af
# Android 8 doesn't know that a key can change, so it still gets the first one.
NEW_KEY_FROM=28
OUT=build/release
FILES=(questline.apk Questline.zip version.txt commit.txt)

stop() { echo "$1" >&2; exit 1; }

[ -f androidApp/google-services.json ] || stop "androidApp/google-services.json is missing, so crashes would not be reported."
[ -f "$KEYSTORE" ] || stop "There is no key at $KEYSTORE."
[ -f "$FIRST_KEYSTORE" ] || stop "There is no key at $FIRST_KEYSTORE."
[ -f "${QUESTLINE_MAC_KEY:-$HOME/.android/questline-mac.p12}" ] || stop "There is no key for the Mac app."
[ -z "$(git status --porcelain)" ] || stop "Commit your changes first."
GH_TOKEN=$(gh auth token --user "${REPO%%/*}")
export GH_TOKEN
commit=$(git rev-parse HEAD)
if [ "${1:-}" = --publish ]; then
    git fetch -q origin main
    [ "$commit" = "$(git rev-parse origin/main)" ] || stop "Only the newest main can be published."
    build=$(gh run list -R "$REPO" --workflow build.yml --branch main --event push --commit "$commit" \
        --json conclusion --jq '.[0].conclusion // ""')
    [ "$build" = success ] || stop "The build of this commit on GitHub is not green."
fi

# The tags and not the releases, because a tag stays when a bad release is deleted. Its number must
# not come back, as the devices that have it would not take the new one.
tags=$(git ls-remote --tags origin 'v*')
last=$(sed -n 's|.*refs/tags/v\([0-9][0-9]*\)$|\1|p' <<<"$tags" | sort -n | tail -1)
next=$((${last:-1} + 1))

if [ "${1:-}" = --publish ]; then
    cd "$OUT" 2>/dev/null || stop "Build it without --publish first, and try it."
    shasum -s -c sums.txt || stop "The files are not the ones that were built. Build them again."
    [ "$(cat commit.txt)" = "$commit" ] || stop "The files are from another commit. Build them again."
    [ "$(cat version.txt)" = "$next" ] || stop "The next number is $next now. Build the files again."
    gh release create "v$next" questline.apk Questline.zip version.txt -R "$REPO" \
        --target "$commit" --title "Questline 1.0.$next" --generate-notes
    exit
fi

rm -rf "$OUT" && mkdir -p "$OUT"
# Firebase needs the mapping of exactly this build, and the build may be published later.
./gradlew :androidApp:assembleRelease -Prelease="$next" -PsendMapping

tools=$(ls -d "${ANDROID_HOME:-$HOME/Library/Android/sdk}"/build-tools/* | sort -V | tail -1)
"$tools/zipalign" 4 androidApp/build/outputs/apk/release/androidApp-release-unsigned.apk "$OUT/questline.apk"
QUESTLINE_KEYSTORE_PASSWORD=${QUESTLINE_KEYSTORE_PASSWORD:-$(security find-generic-password -s questline-release-key -w)}
export QUESTLINE_KEYSTORE_PASSWORD
"$tools/apksigner" sign --lineage tools/questline.lineage --rotation-min-sdk-version "$NEW_KEY_FROM" \
    --ks "$FIRST_KEYSTORE" --ks-pass pass:android \
    --next-signer --ks "$KEYSTORE" --ks-pass env:QUESTLINE_KEYSTORE_PASSWORD "$OUT/questline.apk"
signers=$("$tools/apksigner" verify --min-sdk-version "$NEW_KEY_FROM" --print-certs "$OUT/questline.apk")
grep -q "SHA-1 digest: $SIGNER" <<<"$signers" || stop "This is not the key of the earlier releases."

./gradlew :macApp:layOutApp -Prelease="$next"
tools/sign-mac.sh macApp/build/Questline.app
ditto -c -k --keepParent macApp/build/Questline.app "$OUT/Questline.zip"

echo "$next" > "$OUT/version.txt"
echo "$commit" > "$OUT/commit.txt"
(cd "$OUT" && shasum "${FILES[@]}" > sums.txt)
echo "Built version $next: $OUT/questline.apk and $OUT/Questline.zip"
echo "Try both, and then send them with tools/release.sh --publish"
