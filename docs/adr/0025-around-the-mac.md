# 25. Calendar, reminders and usage on the Mac

**Status:** In use, open for a veto.

## Context

The phone app reads the calendar, rings for reminders and sends usage numbers. The Mac app should do the same with the same rules. Android's ways don't exist there: no `CalendarContract`, no `AlarmManager`, and no library of PostHog for a native Kotlin app.

## Options

| Question | Choice | Not chosen, and why |
|---|---|---|
| Which calendar | **The one of the Calendar app** (EventKit), as [decision 16](0016-phone-calendar.md) for the phone | Google's API: a second login, and a review by Google |
| Who rings | **The app itself**, with one wait for whatever comes next ([decision 12](0012-one-alarm.md)) | Giving macOS all reminders in advance: each change on the phone would have to take them back, and a done task would still ring |
| Which device rings | **Both.** Done on one takes the notification away on the other after the next sync | Only the one in use: the server doesn't know which one that is |
| How to send usage | **PostHog's HTTP interface**, 150 lines in `core:analytics` | Its Swift library: needs Xcode and a bridge. None: we wouldn't know whether anybody uses the notch |
| Crashes and recordings | **None** | Crashlytics and Clarity have nothing for this target |

## What follows

- **A reminder needs the running app.** So "Start at login" in Settings matters more than it looks. What was due while the Mac slept is said when it wakes up, unless it is too late for it
- macOS slows down apps that nobody looks at. The app asks it not to, or a reminder could be late. The Mac may still go to sleep
- The kinds of notifications in Settings are the same for all devices of the user. To keep only the Mac quiet, turn Questline off in System Settings → Notifications
- Only a signed release talks to PostHog. An app that was built from the code prints its events in the Terminal
- Events that wait for the network are in the memory only, so they are lost when the app ends. The numbers can live with that
- **The address that opens one event in the Calendar app is not documented by Apple.** If it stops working, the Calendar app still opens
