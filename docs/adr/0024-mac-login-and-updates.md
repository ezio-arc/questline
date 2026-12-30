# 24. The Mac signs in with the browser and updates itself

**Status:** In use, open for a veto.

## Context

The Mac should have the same list as the phone. It has no Credential Manager, no WorkManager and no Play Store, and the app is not signed by Apple.

## Options

| Question | Choice | Not chosen, and why |
|---|---|---|
| How to sign in | **Google's page in the user's browser**, opened by `ASWebAuthenticationSession`. Supabase sends the browser back to `questline://login` with a code (PKCE) | Google's SDK for the Mac: one more library, and a second client at Google. A web view in the app: Google refuses it |
| Where the login is | **The Keychain** | A file: every program of the user could read it |
| When to sync | **A timer of 5 minutes**, 5 seconds after an own change, after sleep, and when the user looks. [Decision 27](0027-live-sync.md) made it faster | A push from the server: needs an open connection all day for a list that changes a few times |
| How to update | **The GitHub releases of the phone app**, with a `Questline.zip` beside the APK | Sparkle, the usual library for this: more code than the 150 lines that we need, and a second feed to keep |
| Who signs it | **A key of our own** | Apple's, for $99 a year. No key at all: macOS sees a new app in each version, and asks for the Keychain and the calendar again |

## What follows

- The server has to know the address `questline://login`. It is in Supabase under Authentication → URL Configuration → Redirect URLs
- The browser gets only the hash of a random number. A program that catches the code can do nothing without the number itself
- An update has to have the name and the key of the running app. macOS checks this, and also that no file was changed
- An app that was built from the code without the key doesn't look for updates
- The first download still needs `curl` or "Open Anyway", because Apple doesn't know the key
- **If the key is lost, no Mac can update any more**, as with the key of the phone app
