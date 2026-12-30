# 15. Crashlytics for crashes

**Status:** Accepted by the owner, 26 October 2026. PostHog was on this page too and is now [decision 31](0031-posthog.md).

## Context

We want to see crashes. The running cost has to be zero, and no task title may leave the phone.

## Options

| Option | Why, or why not |
|---|---|
| **Firebase Crashlytics** | Free without a limit |
| Sentry | The free plan has a limit for each month, and one app that crashes in a loop uses it up |

## What follows

- It is behind a port of our own, `Logger`
- We take the message out of every error before it is sent, because it can repeat a task title
- `google-services.json` is not in the public repository. A build without it reports no crashes
- Google Analytics is off in the Firebase project (looked up on 30 December 2026), and the app has no code of it
