#!/bin/bash
# Builds and signs the Mac app, as build/release/Questline.zip. It needs a Mac with Apple silicon.
#
#   tools/release-mac.sh 7 1.2.0
set -euo pipefail
cd "$(dirname "$0")/.."

# An option for Gradle can follow the number and the name.
./gradlew :macApp:layOutApp -Prelease="$1" -PreleaseName="$2" "${@:3}"
tools/sign-mac.sh macApp/build/Questline.app
mkdir -p build/release
rm -f build/release/Questline.zip
ditto -c -k --keepParent macApp/build/Questline.app build/release/Questline.zip
echo "Built build/release/Questline.zip"
