# Releases

The app gets its next version from the GitHub releases of this repository and installs it by itself.

```
tools/release.sh --publish          phone, 1 minute after the user
   │                                leaves the app, or every 6 hours.
   │                                Mac, every 6 hours
   ▼                                        │
GitHub release v7                           ▼
├── version.txt  "7"  ◄──────────  is it higher than mine?
├── questline.apk     ◄──────────  phone ─┬► install while nobody
└── Questline.zip     ◄──────────  Mac   ─┘  looks at the app or panel
```

## Send a release

1. Merge into `main`, and check out the newest `main`
2. `tools/release.sh` builds and signs `build/release/questline.apk` and `Questline.zip`, and publishes nothing. Install them on your own phone and Mac and try them. It needs a Mac with Apple silicon
3. `tools/release.sh --publish` builds it again and sends it to everybody

The script counts the version up by itself. It stops when a key is not the one of the earlier releases.

## The keys

Every phone refuses an app with another key. **If the key is lost, no phone can update any more**, and every user has to uninstall the app and loses what is not in a backup.

- The key is `~/.android/debug.keystore` on the owner's Mac. Keep a copy in a safe place that is not this repository
- The Mac app has a key too: `~/.android/questline-mac.p12`, made by `tools/mac-key.sh`. The same is true for it
- `QUESTLINE_KEYSTORE`, `QUESTLINE_MAC_KEY` and `QUESTLINE_KEY_PASSWORD` point the scripts to copies elsewhere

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
