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
2. `tools/release.sh` builds and signs `build/release/questline.apk` and `Questline.zip`. It needs a Mac with Apple silicon. It only sends the names of the code to Firebase, so that crashes can be read
3. **Install both over the last release, open them and try them.** A new installation doesn't show a broken migration of the database
4. `tools/release.sh --publish` sends exactly these files to everybody

The script counts the version up by itself. It stops when a key is not the one of the earlier releases, and `--publish` also when the files are missing, changed or from another commit, when `main` has something newer, or when the build of this commit on GitHub isn't green.

## The keys

Every phone refuses an app with another key. **If the key is lost, no phone can update any more**, and every user has to uninstall the app and loses what is not in a backup.

| Key | Signs | Made by |
|---|---|---|
| `~/.android/questline-release.keystore` | The app for Android 9 and newer. Its password is in the Keychain of the owner's Mac as `questline-release-key` | `tools/android-key.sh` |
| `~/.android/debug.keystore` | The app for Android 8, and it says that phones may trust the key above | Android Studio |
| `~/.android/questline-mac.p12` | The Mac app | `tools/mac-key.sh` |

- Keep a copy of all three, and of the password, in a safe place that is not this repository. `security find-generic-password -s questline-release-key -w` prints the password
- `tools/questline.lineage` is no secret. It proves that the first key trusts the second one, so the app installs over a copy with the first key
- **Google Cloud must know the SHA-1 of a key**, or the Google login fails in an app that it signed. Each key needs an Android client of its own there
- `QUESTLINE_KEYSTORE`, `QUESTLINE_KEYSTORE_PASSWORD`, `QUESTLINE_FIRST_KEYSTORE`, `QUESTLINE_MAC_KEY` and `QUESTLINE_KEY_PASSWORD` (the Mac key) point the scripts to copies elsewhere
- The debug apps of GitHub have a key of their own, in the secret `DEBUG_KEYSTORE`. It never signs a release

## What the user sees

| When | What |
|---|---|
| The first update | A line on Today: allow Questline to install apps. It goes away after one look at that screen of the phone. After a no, Settings → About has the row "Automatic updates" |
| Later updates | Nothing, when Play Protect knows the file |
| Play Protect doesn't know the file | Its question "App scan recommended", once for each version. After a no, a line on Today installs the version with a tap |
| Android 11 and older | A line on Today for each version, and Android's own question |
| On a Mac with the window open | A line on Today installs the version with a tap. With the window closed it comes by itself |
| On a Mac where the app may not write to its own folder | A line on Today that leads to the download page |

On the phone, an update waits:

- **For Wi-Fi, up to 3 days.** The check itself runs on any network. After 3 days the app also takes the file over mobile data, but not while roaming (Android 8 can't tell)
- **Until nobody uses the app.** Not while it is on the screen, while the panel is open, or while a task is half typed in the closed panel

## A bad release

A phone never goes back to a lower version. Fix the bug and send a higher one. Until it arrives, a flag can stop the panel, the sync or the recordings ([flags.md](flags.md)).

- **An app that crashes at its start may never get the fix.** The updater runs in the same app, so the crash can end it first. Those users have to install the new version by hand. That is why step 3 goes over the last release
- **Delete a bad release, but never its tag** (no `--cleanup-tag`). The script takes the next number from the tags, and a number that comes back is no update for whoever has it
- **A broken release sends an error report:** `UPDATE_BROKEN` for a missing file or a `version.txt` without a number, and `UPDATE_REFUSED` for an APK with another version in it or one that Android refuses. A phone doesn't try a refused version again, so only a higher number helps
- When the network or the disk fails, the app tries 5 more times, and then again with the check after 6 hours

## Google Play

Play forbids an app that updates itself. A build for Play must leave out the module `androidUpdate` with its two permissions.
