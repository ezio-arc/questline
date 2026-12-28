# Releases

The app gets its next version from the GitHub releases of this repository and installs it by itself.

```
tools/release.sh --publish          phone, 1 minute after the user
   │                                leaves the app, or every 6 hours
   ▼                                        │
GitHub release v7                           ▼
├── version.txt  "7"  ◄──────────  is it higher than mine?
└── questline.apk     ◄──────────  download ──► install while nobody
                                                looks at the app or panel
```

## Send a release

1. Merge into `main`, and check out the newest `main`
2. `tools/release.sh` builds and signs `build/release/questline.apk`, and publishes nothing. Install it on your own phone and try it
3. `tools/release.sh --publish` builds it again and sends it to everybody

The script counts the version up by itself. It stops when the key is not the one of the earlier releases.

## The key

Every phone refuses an app with another key. **If the key is lost, no phone can update any more**, and every user has to uninstall the app and loses what is not in a backup.

- The key is `~/.android/debug.keystore` on the owner's Mac. Keep a copy in a safe place that is not this repository
- `QUESTLINE_KEYSTORE` and `QUESTLINE_KEY_PASSWORD` point the script to a copy elsewhere

## What the user sees

| When | What |
|---|---|
| The first update | A line on Today: allow Questline to install apps. Android asks for this once |
| Later updates | Nothing, when Play Protect knows the file |
| Play Protect doesn't know the file | Its question "App scan recommended", once for each version. After a no, a line on Today installs the version with a tap |
| Android 11 and older | A line on Today for each version, and Android's own question |

## A bad release

A phone never goes back to a lower version. Fix the bug and send a higher one. Until it arrives, a flag can stop the panel, the sync or the recordings ([flags.md](flags.md)).

## Google Play

Play forbids an app that updates itself. A build for Play must leave out the module `androidUpdate` with its two permissions.
