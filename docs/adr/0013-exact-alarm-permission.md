# 13. `SCHEDULE_EXACT_ALARM`, which the user gives

**Status:** In use. Claude's choice, open for a veto in the review ([#24](https://github.com/ezio4518/questline/pull/24)).

## Context

A reminder has to ring on the minute.

## Options

| Option | Why, or why not |
|---|---|
| **`SCHEDULE_EXACT_ALARM`** | Allowed for every app, but the user has to turn it on in a screen of Android's settings. It is off at first [from Android 14 on](https://developer.android.com/about/versions/14/changes/schedule-exact-alarms) |
| `USE_EXACT_ALARM` | No question, but Google Play keeps it for alarm clocks and calendars |
| No exact alarms | Reminders come late for everybody |

## What follows

- Who says no still gets reminders, only later. The app offers that screen, and Android never asks by itself
