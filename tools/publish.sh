#!/bin/bash
# Sends the files in build/release to every phone and Mac that has the app.
#
#   tools/publish.sh 7 1.2.0
set -euo pipefail
cd "$(dirname "$0")/.."

NUMBER=$1
NAME=$2
REPO=${GITHUB_REPOSITORY:-ezio-arc/questline}
tag=v$NUMBER
commit=$(git rev-parse HEAD)

stop() { echo "$1" >&2; exit 1; }

git fetch -q origin main
git merge-base --is-ancestor "$commit" origin/main || stop "Only a commit of main can be published."
build=$(gh run list -R "$REPO" --workflow build.yml --branch main --event push --commit "$commit" \
    --json conclusion --jq '.[0].conclusion // ""')
[ "$build" = success ] || stop "The build of this commit on GitHub is not green."

echo "$NUMBER" > build/release/version.txt
tagged=$(git ls-remote --tags origin "refs/tags/$tag^{}" | cut -f1)
[ -z "$tagged" ] || [ "$tagged" = "$commit" ] || stop "$tag belongs to another commit."
case $(gh release view "$tag" -R "$REPO" --json isDraft --jq .isDraft 2>/dev/null || true) in
    false) stop "$tag is out already." ;;
    # Left over from a try that failed in the middle.
    true) gh release delete "$tag" -R "$REPO" --yes ;;
esac
# Nobody sees a draft. The devices look at the newest release, so all files have to be there before.
gh release create "$tag" -R "$REPO" --draft --target "$commit" --title "Questline $NAME" --generate-notes \
    build/release/questline.apk build/release/Questline.zip build/release/version.txt
# The tag keeps the name, and stays when a bad release is deleted.
if [ -z "$tagged" ]; then
    git tag -f -a "$tag" -m "Questline $NAME" "$commit"
    git push -q origin "$tag"
fi
gh release edit "$tag" -R "$REPO" --draft=false --latest
