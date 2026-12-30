#!/bin/bash
# Makes a release on this Mac, for when GitHub can't. Usually .github/workflows/release.yml does it.
#
#   tools/release.sh             builds and signs both apps, to try them
#   tools/release.sh --publish   sends these same files to every phone and Mac that has the app
set -euo pipefail
cd "$(dirname "$0")/.."

OUT=build/release

stop() { echo "$1" >&2; exit 1; }

[ -z "$(git status --porcelain)" ] || stop "Commit your changes first."
GH_TOKEN=$(gh auth token --user ezio4518)
export GH_TOKEN
git fetch -q --tags origin
version=$(tools/next-version.sh "$(git branch --show-current)")
[ -n "$version" ] || stop "There is nothing to release."
number=$(sed -n 's/^number=//p' <<<"$version")
name=$(sed -n 's/^name=//p' <<<"$version")
built="$(git rev-parse HEAD) $number $name"

if [ "${1:-}" = --publish ]; then
    [ "$(cat "$OUT/built.txt" 2>/dev/null)" = "$built" ] || stop "Build it without --publish first, and try it."
    (cd "$OUT" && shasum -s -c sums.txt) || stop "The files are not the ones that were built. Build them again."
    exec tools/publish.sh "$number" "$name"
fi

rm -rf "$OUT"
tools/release-android.sh "$number" "$name"
tools/release-mac.sh "$number" "$name"
echo "$built" > "$OUT/built.txt"
(cd "$OUT" && shasum questline.apk Questline.zip built.txt > sums.txt)
echo "Built version $name. Try both, and then send them with tools/release.sh --publish"
