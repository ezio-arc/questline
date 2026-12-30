# 12. One alarm for whatever comes next

**Status:** In use. Claude's choice, open for a veto in the review ([#24](https://github.com/ezio4518/questline/pull/24), [#25](https://github.com/ezio4518/questline/pull/25)).

## Context

Reminders, nudges and the turn of the day all need a time, and any change of a task can move them.

## Options

| Option | Why, or why not |
|---|---|
| **One alarm, worked out again after every change** | Nothing to cancel, so nothing can be forgotten |
| One alarm for each reminder | Each edit has to find and cancel the old ones, also after a restart |
| Only WorkManager | May come many minutes late |

## What follows

- A check every 6 hours sets the alarm again, because Android can delete it without a word
- **One failure silences all that comes after it.** Each alarm sets the next one at its end, so when that fails, nothing rings until the app is opened or the check runs. With one alarm for each reminder, the others would still ring
