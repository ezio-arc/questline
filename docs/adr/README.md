# Decision records

Why the app is built the way it is, one page for each decision. The details of the parts are in [ENGINEERING.md](../ENGINEERING.md).

- The option in bold is the choice.
- The status is only on the page itself. "Open for a veto" means that the owner hasn't decided yet. The owner ends that by merging the pull request without a no. When the owner says more about it, the page gets "Accepted by the owner" with the date.
- A decision that changes gets a new page. The old one stays, and its status names the new one.
- Plans belong in ENGINEERING.md. A page says what was decided and what followed from it.

| # | Decision |
|---|---|
| 1 | [Kotlin Multiplatform, not React Native or Flutter](0001-kotlin-multiplatform.md) |
| 2 | [Supabase for login and sync](0002-supabase.md) |
| 3 | [Package id `io.github.ezio4518.questline`](0003-package-id.md) |
| 4 | [Room 3 as the database on the phone](0004-room-3.md) |
| 5 | [A ViewModel for each screen, and one door for changes](0005-one-way-flow.md) |
| 6 | [What happened is told on a SharedFlow](0006-results-as-a-flow.md) |
| 7 | [Navigation 3 for the screens](0007-navigation-3.md) |
| 8 | [A tap on a task in the panel opens the app](0008-panel-opens-the-app.md) |
| 9 | [The edge panel is off until the user turns it on](0009-panel-off-at-first.md) |
| 10 | [No "hide in chosen apps" for the handle](0010-no-hide-in-chosen-apps.md) |
| 11 | [Notifications go through a port](0011-notifier-port.md) |
| 12 | [One alarm for whatever comes next](0012-one-alarm.md) |
| 13 | [`SCHEDULE_EXACT_ALARM`, which the user gives](0013-exact-alarm-permission.md) |
| 14 | [The speed test runs by hand, and there is no LeakCanary](0014-speed-test-by-hand.md) |
| 15 | [Crashlytics for crashes](0015-crash-reports.md) |
| 16 | [The phone's own calendar, not the Google Calendar API](0016-phone-calendar.md) |
| 17 | [Sync works like a git push](0017-sync.md) |
| 18 | [The first start asks for nothing that the user can't skip](0018-onboarding.md) |
| 19 | [No Maestro](0019-no-maestro.md) |
| 20 | [Clarity records the screens, and the app hides every text itself](0020-hidden-recordings.md) |
| 21 | [Feature flags only stop things](0021-remote-stops.md) |
| 22 | [The app updates itself from GitHub](0022-updates-by-itself.md) |
| 23 | [The Mac app is Compose, compiled for the Mac](0023-mac-app.md) |
| 24 | [The Mac signs in with the browser and updates itself](0024-mac-login-and-updates.md) |
| 25 | [Calendar, reminders and usage on the Mac](0025-around-the-mac.md) |
| 26 | [The model on the device writes titles](0026-titles-by-the-device.md) |
| 27 | [Devices catch up every few seconds](0027-live-sync.md) |
| 28 | [What waits in other services comes into an inbox](0028-inbox.md) |
| 29 | [Jira is read with the user's own API token](0029-jira.md) |
| 30 | [GitHub is read with a fine-grained token](0030-github.md) |
| 31 | [PostHog for events](0031-posthog.md) |
| 32 | [A running app doesn't mean that the user is here](0032-who-opens-the-day.md) |
| 33 | [LeakCanary in the debug app](0033-leakcanary.md) |
| 34 | [A Supabase project of its own for the debug app](0034-debug-server.md) |
| 35 | [The checks run on Blacksmith, and on GitHub when that is used up](0035-blacksmith.md) |
| 36 | [Every merge that changes the app is a release](0036-release-on-merge.md) |
| 37 | [The Mac checks run on CircleCI before they wait for GitHub](0037-mac-checks-on-circleci.md) |
