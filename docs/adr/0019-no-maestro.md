# 19. No Maestro

**Status:** In use, open for a veto. It replaces "Maestro for the happy paths" in the first version of `ENGINEERING.md`. It had a part about feature flags too, which [decision 21](0021-remote-stops.md) replaced.

## Maestro

Maestro taps through the finished app from outside, by a script in YAML.

| | App tests (chosen) | Maestro |
|---|---|---|
| Runs on the real window, database and panel | Yes | Yes |
| Can start with sample tasks, another day or a stopped calendar | Yes, through Koin and the repositories | No. It can [pass arguments and clear the data](https://docs.maestro.dev/reference/commands-available/launchapp), but the app would need code that reads them |
| Three pushes of one task | Sets up the third one | Needs three real days, or a changed clock |
| One more tool and language | No | Yes |

The steps of the planned script have app tests, and the rules between the days have their own. **One step has none:** no app test ticks the last Main Quest and sees the Clean sweep. The rule and the picture of it are tested, the way from the tap to the celebration isn't.

## What follows

- The tests run on one emulator before a pull request, and not on Android 10 and 14 as the first plan said. `minSdk` is lower, and below Android 11 the panel behaves differently, so a change to the panel needs a look on an old version by hand
- A test that needs a newer Android says so itself (`@SdkSuppress`), such as the accessibility checks. `theHandleHidesWhileTheUserTypes` doesn't, and can't pass below Android 11
