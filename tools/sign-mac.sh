#!/bin/bash
# Signs a Mac app with our own key, so that macOS sees every version as the same app.
#
#   tools/sign-mac.sh macApp/build/Questline.app
set -euo pipefail

APP=$1
KEY=${QUESTLINE_MAC_KEY:-$HOME/.android/questline-mac.p12}
SIGNER=80714d41f361054423913960599dd2c87ef8d66f

[ -f "$KEY" ] || { echo "There is no key at $KEY." >&2; exit 1; }
tmp=$(mktemp -d)
keychain=$tmp/sign.keychain-db
password=$(uuidgen)

# codesign looks only into the keychains on the user's list, so ours is there for a moment.
before=()
while IFS= read -r line; do
    line=${line#*\"}
    before+=("${line%\"}")
done < <(security list-keychains -d user)
restore() {
    security list-keychains -d user -s "${before[@]}"
    security delete-keychain "$keychain" 2>/dev/null || true
    rm -rf "$tmp"
}
trap restore EXIT

security create-keychain -p "$password" "$keychain"
security import "$KEY" -k "$keychain" -P "${QUESTLINE_KEY_PASSWORD:-android}" -T /usr/bin/codesign >/dev/null
security set-key-partition-list -S apple-tool:,apple: -s -k "$password" "$keychain" >/dev/null
security list-keychains -d user -s "${before[@]}" "$keychain"

# The programs inside come first, because the signature of the app covers them.
for part in "$APP/Contents/MacOS/title" "$APP"; do
    codesign --force --sign "$SIGNER" --keychain "$keychain" "$part"
done
codesign --verify --strict -R="certificate leaf = H\"$SIGNER\"" "$APP"
echo "Signed $APP"
