# 20. Clarity records the screens, and the app hides every text itself

**Status:** Clarity is accepted by the owner, 26 October 2026, and the switch of its own on 30 December 2026. How the text is hidden is in use, open for a veto.

## Context

A recording shows where a user hesitates, which no event can. No task title, note or calendar event may leave the phone.

Clarity has three modes for hiding, and only its website can change them. The default one hides numbers and typed text, but **not a task title in a list**.

## Options

| Option | Why, or why not |
|---|---|
| Choose "Strict" on the website | It would be the only lock, and one wrong click there would send every title |
| Mark each screen in the code | A new dialog without the mark would send its text |
| **Hide each window as it opens** | A new screen or dialog is hidden without anybody thinking of it |

"Strict" on the website is a second lock.

## What follows

- `ScreenRecording` hides every window before it starts Clarity. Curtains tells it about each new one
- **The website can still show something.** The app hides the root of each window, and a rule on Clarity's website that [shows a certain kind of view](https://learn.microsoft.com/en-us/clarity/mobile-sdk/clarity-sdk-masking) can win for the views below it. So no such rule may be made there
- Curtains needs an inner part of Android. If a new Android version takes that away, nothing is recorded
- A recording shows boxes, colours and taps, and no words, not even our own. What Clarity sends beside the pictures is in [observability.md](../observability.md)
- A stop ends the recording, but not the sending of what is on the phone already ([flags.md](../flags.md))
- **The user has to say yes twice.** "Share recordings of the screens" in Settings is off at first, and it only works while "Share anonymous usage" is on. The first start doesn't ask for it, so there are few recordings
- Only the release app records, from Android 10 on. An older phone doesn't show the switch. The edge panel is never recorded, because it belongs to no activity
