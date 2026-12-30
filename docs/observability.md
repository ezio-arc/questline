# Events and metrics

Each success metric of the product spec (section 3) as a formula over the events in section 10. Every formula counts people (`user`) or tasks inside one time window. No event ever holds a title, a note or calendar content. The queries for them are in [dashboards.md](dashboards.md).

| Metric | Formula | Target |
|---|---|---|
| Activation | users with 3 or more `task_created` and 1 or more `task_completed` in their first 24 hours ÷ new users | 60% |
| Panel adoption | `task_completed` with `surface = panel` ÷ all `task_completed` without those of `surface = sync` | 50% |
| D30 retention | users who used the app on day 30 after their first event ÷ users whose first event was 30 days ago | 25% |
| Ghost rate | `task_pushed` where `push_count_after = 3` ÷ `task_created` without Bonus Quests | under 10% |
| Main Quest clear rate | `day_closed` with `main_done = main_total` ÷ all `day_closed` | 40% |
| Lock-in ritual | users with `ritual_completed` where `ritual = lock_in` on 4 or more days of a week ÷ users who used the app that week | 30% |

**Used the app** means at least one event that the user caused. These come without them: `day_closed`, `notice_sent`, `notice_capped`, `panel_health_issue`, `calendar_connected`, and every event with `surface = rollover` or `sync`. `app_opened` came in later: before it, somebody who only looked was missing, so retention and new users from before and after don't compare.

## What the numbers can't show

- **The same task twice.** Events hold no task id. A task that stays after "Do it today" isn't counted again, but one with a new date can reach a third push again.
- **An undo takes nothing back.** A task that was ticked by mistake counts as completed, and once more after the real tick.
- **A person with two devices** counts as two users.

## What is sent, and where

`core:analytics` makes the events from what the rules decided, so no screen has to remember to. An event can't hold text: `Properties` takes only numbers, yes or no, and names from the code.

### The events

| Event | Properties | Good to know |
|---|---|---|
| `app_opened` | | The user opened the app or the panel, or on the Mac the window or the notch. At most once a day on each device. A Mac app that only runs doesn't send it ([decision 32](adr/0032-who-opens-the-day.md)) |
| `task_created` | `surface`, `tier`, `parsed_tokens_count` | A duplicated task counts too. `parsed_tokens_count` is missing when nobody typed the task |
| `task_completed` | `surface`, `tier`, `outcome`, `push_count` | |
| `task_pushed` | `surface`, `tier`, `push_count_after` | The end of the day pushes too, with `surface = rollover` |
| `final_boss_resolved` | `choice` | `today`, `date`, `vault` or `drop` |
| `task_reordered` | `surface`, `crossed_divider` | |
| `clean_sweep` | `main_count` | |
| `day_closed` | `main_total`, `main_done` | Only for a day that had a Main Quest |
| `ritual_completed` | `ritual`, `duration_s` | `lock_in` or `wrap_up`, once a day. `duration_s` counts only the time on the screen |
| `catchup_shown` | `days_missed`, `items_count` | When the user sees Catch-up. A day that opens in the panel or the notch sends nothing. `days_missed` is missing when nobody knows it |
| `wording_mode_changed` | `mode` | |
| `panel_opened` | `time_to_first_action_ms`, `closed_without_action` | Only the panel of the phone |
| `panel_health_issue` | `reason`, `device_brand` | See below |
| `offer_answered` | `permission`, `action` | The line on Today that offers a permission. `turn_on` or `not_now` |
| `permission_asked` | `permission` | A question of the phone, or a screen of its settings, opened |
| `permission_result` | `permission`, `granted` | The user is back. `granted = false` also means that nothing was changed |
| `calendar_connected` | `state`, `calendars_count` | See below |
| `notice_sent`, `notice_opened`, `notice_capped` | `kind` | The buttons of a notification count as what they do, with `surface = notification` |
| `onboarding_step` | `step`, `action`, `repeated` | See below |

- **`surface`** is `app`, `panel`, `share` or `notification`. It is `sync` for a task that somebody finished in Jira or GitHub.
- **`permission`** is `overlay`, `notifications`, `exact_alarm`, `battery`, `calendar` or `install`. More `permission_asked` than `permission_result` means that users got lost on the way.
- **`reason`** of `panel_health_issue` is `not_allowed`, `stopped` (the phone ended the panel), `crashed`, `start_refused` (sent once, until the panel runs again) or `ended_by_user` (Force stop, or Stop under Active apps). Before Android 11 the phone doesn't say why an app ended, so nobody is blamed there.
- **`state`** of `calendar_connected` is `granted`, `turned_off` (the switch in Settings), `revoked` (the permission is gone) or `no_calendar`. `revoked` is sent at each start for as long as the permission is missing, so count users and not events.
- **`onboarding_step`** is sent when the user leaves a page. The question about the usage is on the page `phone`, so nothing comes from the pages before it, unless somebody who shares already looks at them again. `action` is `done` or `skipped`. Without an account the first page is `skipped`, and a page that the user only read is `done`. `repeated` is true for a second look at the pages from Settings. Somebody who signs in and has tasks already skips the pages from `tiers` to the panel or the notch, and `first_task`.

### Where it goes

Only a build with a release number sends anything, and only while [the switch](#the-switch) is on. Every other build writes the events to the log (`adb logcat -s QuestlineEvents` on the phone).

- **Events go to PostHog in the EU.** The app drops every event that PostHog makes by itself, because a crash can repeat a task title.
- **PostHog adds** the maker and the model of the phone, the screen size, the versions of Android and of the app, the language and a random id for the installation. The app keeps a list of what may go out. Everything else stays on the phone, also what a later version of PostHog adds.
- **PostHog sees the IP address**, as every server does. The app asks it not to look up the place. Whether it keeps the address is a setting of the project, [Discard client IP data](https://posthog.com/docs/privacy/data-storage).
- **The Mac sends the same events**, with `$os = macOS`. It adds only the versions of macOS and of the app, and a random id of its own. The notch counts as `surface = panel`, but it sends no `panel_opened`. It has no recordings and no crash reports.
- **PostHog also tells the app what has to stop** ([flags.md](flags.md)). That question holds the random id and the time zone.
- **Nothing links an id to the account.**
- **The emulator counts too**, with `$is_emulator = true`. Each chart needs a filter for that.
- **Recordings of the screens go to Microsoft Clarity**, from Android 10 on and only after a yes of their own, with every text and picture hidden ([ADR 20](adr/0020-hidden-recordings.md)). Clarity also sends the time zone, the user agent, the model of the phone, the screen size, whether the developer options and USB debugging are on, how often the phone was started, where the app was installed from, and a random id that stays. By default they go out on Wi-Fi only, which is [a setting on Clarity's website](https://learn.microsoft.com/en-us/clarity/mobile-sdk/sdk-data-capture-rules).
- **Crashes go to Firebase Crashlytics.** A report holds the type of the error, the stack, and our last log lines without the debug ones. The message of an error is taken out, because it can repeat a task title, and so are the messages of the errors behind it. Only an `OutOfMemoryError` keeps its message, which holds sizes. Crashlytics adds the model and the state of the phone, such as free memory, and [random ids for the installation and the session](https://firebase.google.com/support/privacy).

### The switch

**"Share anonymous usage"** is off until the user turns it on. The first start asks once, on the page "What your device should allow", and **Settings → Data** has the same switch.

- **Before a yes nothing is sent**: no event, no crash report, no recording and no question about [stops](flags.md). The app starts neither PostHog nor Clarity. Firebase starts with the app, but its manifest entry keeps the collection off
- **Who has the app already keeps the stored answer.** Without one, nobody has agreed, so it is off
- **Crash reports go along with the switch**, on the phone. The Mac app has none, and says so
- **Recordings have a second switch below it**, "Share recordings of the screens". It is off at first too, does nothing while the first one is off, and is only there from Android 10 on

What still waits on the device when the switch goes off:

| | What happens to it |
|---|---|
| Events on the Mac | Thrown away |
| Events on the phone | Deleted |
| Crash reports | Deleted |
| Recordings | Clarity still sends the ones that waited for Wi-Fi. It can only pause, not delete |
