# 14. The speed test runs by hand, and there is no LeakCanary

**Status:** In use. Claude's choice, open for a veto in the review ([#23](https://github.com/ezio4518/questline/pull/23)).

## Context

The panel has to open in under 200 ms and must not collect memory.

## Options

| Option | Why, or why not |
|---|---|
| **Macrobenchmark before a release** | The same machine each time, so two runs can be compared |
| Macrobenchmark on GitHub | An emulator on a shared machine jumps too much to stop a PR with |
| LeakCanary | Left out because it puts a second icon next to the debug app. Windows and views were counted by hand instead, and nothing piled up |

## What follows

- Nobody notices a slower panel until somebody runs the test
- The count by hand only covers the day on which it was done. The icon of LeakCanary [can be turned off](https://square.github.io/leakcanary/recipes/), so nothing speaks against having it in the debug app
- The first run ([#23](https://github.com/ezio4518/questline/pull/23)) had 37 ms from the start of the opening to the first frame in the usual case, and 97 ms in the slowest of 15. That was an emulator on a fast Mac, so a phone is slower. The test has a fuller day now, so these numbers only show the size. To compare, run it before and after a change on the same machine ([ENGINEERING.md](../ENGINEERING.md))
