# 16. The phone's own calendar, not the Google Calendar API

**Status:** Accepted by the owner, 26 December 2026. It replaces the choice in the first version of `ENGINEERING.md`.

## Context

Today shows the next meeting and the free time. The app only reads, and never writes.

## Options

| Option | Why, or why not |
|---|---|
| **The calendar store of Android** | One permission, no login, works offline, and any account on the phone counts, not only Google |
| Google Calendar API | Needs a second Google login and a review by Google before a public launch. A company can forbid it |

## What follows

- No table of our own. Android's store is the copy on the phone, and it tells us about every change
- How fresh an event is depends on how often the phone syncs the account
- The store doesn't say that an event is focus time or out of office. Free time counts them like any other event, so the sum is right. An event that is marked as "free" takes no time
- A calendar that is not synced to the phone can't be shown
- **A work profile is a separate store.** Its meetings aren't in ours, so a phone with a private and a work side shows a free day. Android has [a way to ask for them](https://developer.android.com/reference/android/provider/CalendarContract.Calendars#ENTERPRISE_CONTENT_URI), if the company allows it. Questline doesn't use it yet
- iOS has a store of its own, so it needs a second reader behind the port `PhoneCalendar`
