# Stopping a part of the app from afar

When a part of the app does harm, a feature flag in PostHog turns it off for users who have the app already and share the usage. They need no update.

| Flag | What stops | What the user sees |
|---|---|---|
| `stop-panel` | The edge panel of the phone. The notch of the Mac keeps running | A notice on Today and in Settings. The switch stays as the user left it |
| `stop-sync` | The backup, in both directions | A notice in Settings. The tasks stay on the device |
| `stop-recording` | The screen recordings of the phone | Nothing |

## Stop something

1. PostHog → **Feature flags → New → Boolean flag**.
2. As the key, take one of the names above. With the version code behind it, such as `stop-panel-7`, only that version stops.
3. Release it to everyone, at 100%, and save.

**To start the part again**, disable the flag or delete it. A panel that ran before the stop only comes back with the app, so a notification says "The panel works again. Open the app to get it back."

**After a leak in the recordings**, the flag isn't enough. It stops the capturing only: what a phone has stored already still goes to Clarity. One recording can't be deleted there, [only the whole project](https://learn.microsoft.com/en-us/clarity/faq).

Example: version 7 has a panel that crashes. `stop-panel-7` ends it today. Version 8 with the fix doesn't know that flag, so its panel runs.

## When it arrives

- The app asks when it opens and before each sync, and in the background every 6 hours. With the edge panel on, and on a Mac, it asks about once an hour
- It asks at most once an hour, unless the system ended the app in between. The time that the phone sleeps counts too
- When the user comes back to the app, the panel waits up to 3 seconds for the answer. Without one it follows the last answer
- The device keeps the last answer, so a stop also holds offline. Without any answer, everything runs

## The limit

PostHog's free plan has [1,000,000 flag requests a month](https://posthog.com/docs/feature-flags/cutting-costs). A phone that asks every hour needs about 720 of them, so the limit is near 1,400 such phones. After that PostHog sends no flags until the next month. The stops that a device knows stay, and **a new stop reaches nobody**.

## Who it doesn't reach

- **Everybody who doesn't share the usage, which is off at first.** The app doesn't talk to PostHog then, and an old stop ends too. Only an update helps there. When the settings file of the app breaks, it starts again with sharing off
- The debug app. An app test uses `LocalStops`

A new stop is one more line in `Stoppable`, and a check where that part starts.
