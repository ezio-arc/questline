# 20. Clarity records the screens, and the app hides every text itself

**Status:** Clarity is accepted by the owner, 26 October 2026. How the text is hidden is in use, open for a veto.

## Context

A recording shows where a user hesitates, which no event can. No task title, note or calendar event may leave the phone.

Clarity has three modes for hiding, and only its website can change them. The default one hides numbers and typed text, but **not a task title in a list**.

## Options

| Option | Why, or why not |
|---|---|
| Choose "Strict" on the website | One wrong click there would send every title |
| Mark each screen in the code | A new dialog without the mark would send its text |
| **Hide each window as it opens** | A new screen or dialog is hidden without anybody thinking of it |

The bold one is the choice. "Strict" on the website is a second lock.

## What follows

- `ScreenRecording` hides every window before it starts Clarity. Curtains tells it about each new one
- Curtains needs an inner part of Android. If a new Android version takes that away, nothing is recorded
- A recording shows boxes, colours and taps, and no words, not even our own
- Only the release app records, from Android 10 on, and only while "Share anonymous usage" is on. The edge panel is never recorded, because it belongs to no activity
