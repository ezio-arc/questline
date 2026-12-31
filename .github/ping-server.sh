#!/bin/sh
# Calls ping() of supabase/migrations with the address and the public key that the app has.
#
#   .github/ping-server.sh           calls it
#   .github/ping-server.sh --check   only looks whether it finds the address and the key
set -eu
server="$(dirname "$0")/../core/sync/src/commonMain/kotlin/io/github/ezio4518/questline/core/sync/QuestlineServer.kt"
# The file also has the server of the debug app.
real=$(sed -n '/val realServer/,/^)/p' "$server")
url=$(printf '%s\n' "$real" | sed -n 's/.*url = "\(.*\)".*/\1/p')
key=$(printf '%s\n' "$real" | sed -n 's/.*key = "\(.*\)".*/\1/p')
case "$url$key" in
  *[[:space:]]*) echo "More than one address or key in $server" >&2; exit 1 ;;
esac
[ -n "$url" ] && [ -n "$key" ] || { echo "No address or key in $server" >&2; exit 1; }
[ "${1:-}" != --check ] || exit 0

curl --fail-with-body --silent --show-error --max-time 30 --retry 5 --retry-all-errors \
  --request POST "$url/rest/v1/rpc/ping" \
  --header "apikey: $key" --header "Content-Type: application/json" --data '{}'
echo
