# 33. LeakCanary in the debug app

**Status:** Accepted by the owner, 30 December 2026.

## Context

[Decision 14](0014-speed-test-by-hand.md) left LeakCanary out because of its second icon, and counted windows and views by hand. That count only covers the day on which it was done.

## Options

| Option | Why, or why not |
|---|---|
| Count by hand | Nobody does it again for each change |
| **LeakCanary in the debug app, without its icon** | It watches all the time. `leak_canary_add_launcher_icon` turns the icon off |

## What follows

- It is not in the release app
- A leak shows a notice on the phone, and a tap on it opens the report
- The speed test still runs by hand, as decision 14 says
