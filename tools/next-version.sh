#!/bin/bash
# Prints the number and the name of the next release, as in "number=7" and "name=1.2.0". Prints
# nothing when the app is the same as in the last release.
#
#   tools/next-version.sh quest/links boss/crash     what was merged since then. A quest is a new
#                                                    feature, so the middle number goes up
#
# The tags count and not the releases, because a tag stays when a bad release is deleted. Its number
# must not come back, as the devices that have it would not take the new one.
set -euo pipefail
cd "$(dirname "$0")/.."

# 1.0.1 and 1.0.2 were installed by hand and have no tag.
last=2
name=1.0.2
tag=$(git tag --list 'v*' | grep -E '^v[0-9]+$' | sort -V | tail -1 || true)
if [ -n "$tag" ]; then
    last=${tag#v}
    name=$(git tag --list --format='%(contents:subject)' "$tag" | sed 's/^Questline //')
    # A build that finished late must not bring back older code with a higher number.
    git merge-base --is-ancestor "$tag" HEAD || { echo "$tag is newer than this commit." >&2; exit; }
    # None of these are in the app.
    if git diff --quiet "$tag" HEAD -- . ':!*.md' ':!docs' ':!.github' ':!.circleci' ':!tools' ':!supabase' \
        ':!benchmark' ':!core/testing' ':!**/src/*Test/**' ':!**/src/test/**'; then
        echo "The app is the same as in $tag." >&2
        exit
    fi
fi

IFS=. read -r major minor patch <<<"$name"
name=$major.$minor.$((patch + 1))
for branch in "$@"; do
    [[ $branch != quest/* ]] || name=$major.$((minor + 1)).0
done
echo "number=$((last + 1))"
echo "name=$name"
