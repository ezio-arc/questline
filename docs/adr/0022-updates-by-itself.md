# 22. The app updates itself from GitHub

**Status:** Asked for by the owner. The way it is done is open for a veto.

## Context

The app is not on Google Play yet. Users must get each new version without doing anything.

## Options

| Option | Why, or why not |
|---|---|
| Google Play | The only way that is always silent. It costs $25 once, and is on hold |
| New code without an install, as in React Native | Kotlin is compiled into the app. Loading code from the network would go around Android's check of the signature |
| Firebase App Distribution | Each user needs an invitation and has to tap for each version |
| **GitHub releases, and Android's `PackageInstaller`** | Free. From Android 12 on, an app may update itself without a question |

## What follows

- Android checks that the new version has the same key. So a changed file, or a wrong address, can't install anything
- The user has to allow it once, because Android asks this of every app that installs something
- **Play Protect can still ask.** It opens its own question for a file that Google has never seen, which is each new version. Google documents no way for an app to avoid it
- The app tries each version once by itself, so that this question doesn't come back again and again
- The app is loaded on Wi-Fi first. After 3 days without one, mobile data counts too, but never while roaming
- Today asks for the permission until the user has looked at Android's screen for it once. After that it is a row in Settings
- An install ends the app. It waits until neither the app nor the panel is in use, and alarms and panel start again after it
- From 2027 on, Google wants developers outside Play to register too. Without it, updates can fail
- [releases.md](../releases.md) says how to send one
