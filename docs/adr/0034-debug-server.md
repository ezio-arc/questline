# 34. A Supabase project of its own for the debug app

**Status:** Accepted by the owner, 30 December 2026.

## Context

The debug app used the same Supabase project as the release. After a sign-in there, every try would write into a real account, and "Delete account" would be a real one too.

## Options

| Option | Why, or why not |
|---|---|
| One project, and care | Works until somebody forgets it once |
| **A second free project** | Nothing that is tried can reach a real account. The free plan allows two projects |
| Supabase on the own computer | Needs Docker, and a phone can't reach it without more work |

## What follows

- **Only an app with a release number uses the real project**, on the phone and on the Mac. `tools/release.sh` sets the number. A build with `-Prelease=2` for a try is on the real project too
- The login of the debug project has a name of its own on the device. So a debug app that is installed over the real one starts signed out, and the real login is still there afterwards
- **The tasks on the device are still the same ones.** Don't sign in to the debug project in an app that has real tasks, or they are uploaded there
- Each migration goes into both projects, first into the debug one
- The Google login of the debug project needs a client ID and a secret of its own in Supabase. Without them, the debug app works without an account
- A free project [pauses after a week without use](https://supabase.com/docs/guides/platform/free-project-pausing). One click in the dashboard starts it again
