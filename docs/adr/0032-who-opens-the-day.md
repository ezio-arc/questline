# 32. A running app doesn't mean that the user is here

**Status:** In use, open for a veto.

## Context

The first command of a day moves yesterday's open tasks on. It also used to say "the user is here", which ends the quiet time after three days away and opens Catch-up. A Mac app runs day and night, so there the two are not the same.

## Options

| Option | Why, or why not |
|---|---|
| One command for both, as on the phone | A Mac that runs through a holiday would count as a user who was there every day, and Catch-up would never come |
| **`StartDay` from the clock, `OpenApp` from the user** | Only a look at the list or a press counts as being here |

## What follows

- In both cases the Mac first asks the server what other devices did, for at most 3 seconds. Without that, it would push a task that was done on the phone last night
- On the phone the alarm sends `StartDay` too, and the app and the panel send `OpenApp`
- A new surface has to decide which of the two it means
