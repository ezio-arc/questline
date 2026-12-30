#!/bin/bash
# Starts an Android emulator on a Linux machine of GitHub, runs the command and stops it again.
#
#   .github/with-emulator.sh tools/try-android.sh new.apk
set -euo pipefail

# The release app is only for ARM. This image can run such an app on the Intel processor.
IMAGE="system-images;android-34;google_apis;x86_64"
SDK=$ANDROID_HOME
# Without it, avdmanager and the emulator look in different folders on GitHub's machines.
export ANDROID_AVD_HOME=$HOME/.android/avd
mkdir -p "$ANDROID_AVD_HOME"
export PATH="$SDK/cmdline-tools/latest/bin:$SDK/platform-tools:$SDK/emulator:$PATH"

echo 'KERNEL=="kvm", GROUP="kvm", MODE="0666", OPTIONS+="static_node=kvm"' |
    sudo tee /etc/udev/rules.d/99-kvm4all.rules >/dev/null
sudo udevadm control --reload-rules
sudo udevadm trigger --name-match=kvm

(yes || true) | sdkmanager --licenses >/dev/null
sdkmanager emulator platform-tools "$IMAGE" >/dev/null
echo no | avdmanager create avd --force -n release -k "$IMAGE" -d pixel_6 >/dev/null
emulator -avd release -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect >emulator.log 2>&1 &
trap 'adb emu kill >/dev/null 2>&1 || true' EXIT
timeout 300 adb wait-for-device shell 'while [ "$(getprop sys.boot_completed)" != 1 ]; do sleep 2; done' ||
    { tail -30 emulator.log; exit 1; }
"$@"
