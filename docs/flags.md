# Stopping a part of the app from afar

When a part of the app does harm, a feature flag in PostHog turns it off for users who have the app already. They need no update.

| Flag | What stops | What the user sees |
|---|---|---|
| `stop-panel` | The edge panel | A notice on Today and in Settings. The switch stays as the user left it |
| `stop-sync` | The backup, in both directions | A notice in Settings. The tasks stay on the phone |
| `stop-recording` | The screen recordings | Nothing |

## Stop something

1. PostHog → **Feature flags → New → Boolean flag**.
2. As the key, take one of the names above. With the version code behind it, such as `stop-panel-7`, only that version stops.
3. Release it to everyone, at 100%, and save.

**To start the part again**, disable the flag or delete it.

Example: version 7 has a panel that crashes. `stop-panel-7` ends it today. Version 8 with the fix doesn't know that flag, so its panel runs.

## When it arrives

- The app asks when it opens, and in the background every 6 hours. With the edge panel on, and on a Mac, it asks about once an hour
- It asks at most once an hour, unless Android ended the app in between
- The phone keeps the last answer, so a stop also holds offline. Without any answer, everything runs

## Who it doesn't reach

- A user who turned off "Share anonymous usage". The app doesn't talk to PostHog then, and an old stop ends too
- The debug app. An app test uses `LocalStops`

A new stop is one more line in `Stoppable`, and a check where that part starts.
