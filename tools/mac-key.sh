#!/bin/bash
# Makes the key that signs the Mac app. Needed only once: every release has to have the same one.
set -euo pipefail

KEY=${QUESTLINE_MAC_KEY:-$HOME/.android/questline-mac.p12}
export QUESTLINE_KEY_PASSWORD=${QUESTLINE_KEY_PASSWORD:-android}

[ ! -e "$KEY" ] || { echo "There is a key already: $KEY" >&2; exit 1; }
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
cat > "$tmp/key.cnf" <<END
[req]
distinguished_name = name
x509_extensions = use
prompt = no
[name]
CN = Questline
[use]
basicConstraints = critical, CA:false
keyUsage = critical, digitalSignature
extendedKeyUsage = critical, codeSigning
END
# Not the openssl of Homebrew, as macOS can't read its p12 files.
/usr/bin/openssl req -x509 -newkey rsa:2048 -nodes -days 10950 -config "$tmp/key.cnf" \
    -keyout "$tmp/key.pem" -out "$tmp/cert.pem" 2>/dev/null
mkdir -p "$(dirname "$KEY")"
(umask 077 && /usr/bin/openssl pkcs12 -export -inkey "$tmp/key.pem" -in "$tmp/cert.pem" \
    -out "$KEY" -passout env:QUESTLINE_KEY_PASSWORD)
echo "Made $KEY. Keep a copy in a safe place that is not this repository."
signer=$(/usr/bin/openssl x509 -in "$tmp/cert.pem" -noout -fingerprint -sha1 |
    sed 's/.*=//; s/://g' | tr 'A-F' 'a-f')
echo "Put this line into tools/sign-mac.sh:"
echo "SIGNER=$signer"
