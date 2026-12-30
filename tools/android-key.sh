#!/bin/bash
# Makes the key that signs the releases for phones. Needed only once: every release has to have the
# same one.
set -euo pipefail
cd "$(dirname "$0")/.."

KEY=${QUESTLINE_KEYSTORE:-$HOME/.android/questline-release.keystore}
FIRST_KEY=${QUESTLINE_FIRST_KEYSTORE:-$HOME/.android/debug.keystore}
# The name of the password in the Keychain, also in tools/release-android.sh.
PASSWORD_ITEM=questline-release-key

[ ! -e "$KEY" ] || { echo "There is a key already: $KEY" >&2; exit 1; }
QUESTLINE_KEYSTORE_PASSWORD=$(openssl rand -hex 24)
export QUESTLINE_KEYSTORE_PASSWORD
# From the input, because every program on the Mac can read the arguments of a command.
security -i <<<"add-generic-password -a questline -s $PASSWORD_ITEM -w $QUESTLINE_KEYSTORE_PASSWORD"
umask 077
keytool -genkeypair -keystore "$KEY" -storetype PKCS12 -storepass:env QUESTLINE_KEYSTORE_PASSWORD \
    -alias questline -keyalg RSA -keysize 4096 -validity 10950 -dname "CN=Questline" 2>/dev/null

tools=$(ls -d "${ANDROID_HOME:-$HOME/Library/Android/sdk}"/build-tools/* | sort -V | tail -1)
# Says that the first key trusts this one, so that the app installs over the one with the first key.
"$tools/apksigner" rotate --out tools/questline.lineage \
    --old-signer --ks "$FIRST_KEY" --ks-pass pass:android \
    --new-signer --ks "$KEY" --ks-pass env:QUESTLINE_KEYSTORE_PASSWORD

echo "Made $KEY. Its password is in the Keychain as $PASSWORD_ITEM."
echo "Keep a copy of both in a safe place that is not this repository."
signer=$(keytool -list -v -keystore "$KEY" -storepass:env QUESTLINE_KEYSTORE_PASSWORD 2>/dev/null |
    sed -n 's/.*SHA1: //p' | head -1)
echo "Add an Android client with this SHA-1 in Google Cloud, or the Google login fails: $signer"
echo "Put this line into tools/release-android.sh:"
echo "SIGNER=$(tr -d ':' <<<"$signer" | tr 'A-F' 'a-f')"
