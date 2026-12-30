#!/bin/bash
# Builds and signs the app for phones, as build/release/questline.apk.
#
#   tools/release-android.sh 7 1.2.0
#
# Every release needs the same keys. With other ones, no phone can update any more.
set -euo pipefail
cd "$(dirname "$0")/.."

NUMBER=$1
NAME=$2
KEYSTORE=${QUESTLINE_KEYSTORE:-$HOME/.android/questline-release.keystore}
FIRST_KEYSTORE=${QUESTLINE_FIRST_KEYSTORE:-$HOME/.android/debug.keystore}
SIGNER=0a1e0c24712e2dd340bb360b0d06bc4cc7dd82af
# Android 8 doesn't know that a key can change, so it still gets the first one.
NEW_KEY_FROM=28
APK=build/release/questline.apk

stop() { echo "$1" >&2; exit 1; }

[ -f androidApp/google-services.json ] || stop "androidApp/google-services.json is missing, so crashes would not be reported."
[ -f "$KEYSTORE" ] || stop "There is no key at $KEYSTORE."
[ -f "$FIRST_KEYSTORE" ] || stop "There is no key at $FIRST_KEYSTORE."

mkdir -p build/release
# Firebase needs the mapping of exactly this build, and the build may be published later.
./gradlew :androidApp:assembleRelease -Prelease="$NUMBER" -PreleaseName="$NAME" -PsendMapping

tools=$(ls -d "${ANDROID_HOME:-$HOME/Library/Android/sdk}"/build-tools/* | sort -V | tail -1)
"$tools/zipalign" -f 4 androidApp/build/outputs/apk/release/androidApp-release-unsigned.apk "$APK"
QUESTLINE_KEYSTORE_PASSWORD=${QUESTLINE_KEYSTORE_PASSWORD:-$(security find-generic-password -s questline-release-key -w)}
export QUESTLINE_KEYSTORE_PASSWORD
"$tools/apksigner" sign --lineage tools/questline.lineage --rotation-min-sdk-version "$NEW_KEY_FROM" \
    --ks "$FIRST_KEYSTORE" --ks-pass pass:android \
    --next-signer --ks "$KEYSTORE" --ks-pass env:QUESTLINE_KEYSTORE_PASSWORD "$APK"
signers=$("$tools/apksigner" verify --min-sdk-version "$NEW_KEY_FROM" --print-certs "$APK")
grep -q "SHA-1 digest: $SIGNER" <<<"$signers" || stop "This is not the key of the earlier releases."
echo "Built $APK"
