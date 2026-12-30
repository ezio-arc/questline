# 27. Devices catch up every few seconds

**Status:** The owner asked for the same data on all devices at all times. The way is open for a veto.

## Context

A change went out within seconds, but the other device noticed late: a Mac after up to 5 minutes, an open phone only when the app was opened again, and a closed phone after up to 6 hours.

## The way it works

`sync_head` has one number for each user, which grows with every push. A device compares it with the number that it saw last, and pulls only when they differ.

| Device | Looks |
|---|---|
| Phone, app or edge panel open | every 10 seconds, and at once when it opens |
| Mac | every 15 seconds while a display is on, and at once when the user looks. With the display off, a whole sync every 5 minutes |
| Phone, nothing open | about every 15 minutes, the shortest time that Android allows |

An own change goes out 2 seconds after the last one, instead of 5.

## Options

| Option | Why, or why not |
|---|---|
| **Ask for the number** | No new library and no change on the server. It works again by itself after a lost network |
| Supabase Realtime | Within a second, but it needs an open connection with its own protocol, and another HTTP engine on Android, whose current one has no web sockets |
| A push through Firebase | The only way to reach a closed phone at once. It needs code on the server that knows a key of Google |

## What follows

- A change shows on the other open device after about 7 seconds on average and 12 at most, on a Mac after 10 and 17, plus the time of the requests
- **A closed phone can be 15 minutes late**, and later while Android saves power. A reminder that was set on the Mac for a time soon can be missed there. The push through Firebase would repair that
- When the server refuses, the next look comes after 30 seconds, and after twice the time with each further problem, up to 5 minutes. An app that is too old waits 5 minutes at once. This holds also when the user opens the list again, and a sync that worked ends it. Being offline slows nothing down
- A look that finds nothing writes nothing, and shows nothing in the settings. It never makes a real sync wait, also when the server doesn't answer
