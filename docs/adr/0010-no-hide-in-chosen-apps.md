# 10. No "hide in chosen apps" for the handle

**Status:** In use. Claude's choice, open for a veto in the review ([#21](https://github.com/ezio4518/questline/pull/21)).

## Context

The product spec wants the handle to stay away from apps that the user picks.

## Options

| Option | Why, or why not |
|---|---|
| **Left out** | From Android 11 on, the handle hides for the keyboard and for full screen, without any permission |
| Usage access | Shows us every app that the user opens. That is a lot to ask for a small gain |
| Accessibility service | Ruled out by the product spec |

## What follows

- Where the handle is in the way, the user can make it thinner or turn the panel off. Both count for every app
- On Android 8 to 10 the handle can't see the keyboard or a full screen app, so it never hides there
