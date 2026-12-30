# Questline — Engineering Requirements & Architecture (V1)

> Companion to the product spec (`CLAUDE.md`). Product spec wins on behaviour; this doc owns *how*.
> Status: stack decisions locked with owner, 26 Oct 2026 (backend=Supabase, DB=Room, iOS UI=Compose Multiplatform, observability=Crashlytics+PostHog+Clarity, ₹0 budget). Library versions marked (verify) should be re-checked at project setup.

---

## 0. Engineering constraints derived from the product spec

| # | Constraint | Source | Engineering consequence |
|---|---|---|---|
| E1 | Panel opens **<200 ms** on 2024 mid-range (6 GB) | §7 AC | Panel reads **local DB only**, same process, pre-warmed; opening never waits for the network |
| E2 | Fully useful with **zero integrations / offline** | §3 principle 5 | Local-first; sync and calendar are additive layers |
| E3 | Rollover runs at day boundary **with app closed** | §6 F5 AC | Exact alarms + idempotent rollover job; must also run lazily on next open (catch-up for missed alarms) |
| E4 | Cross-platform core, Android-lead, iOS V1.5 | §14a | KMP shared core; platform code only for surfaces |
| E5 | No Accessibility service | §2 rejected | Overlay permission only; accept its detection limits (see §4.5) |
| E6 | Solo dev, personal project | §0 | Zero-ops backend, free tiers, boring tech, few moving parts |
| E9 | **₹0 recurring budget** — free tiers / open source only (owner, 26 Oct) | owner | Paid tools (e.g. Datadog) excluded; prefer open source with self-host escape. Only unavoidable costs: Play Console $25 one-time; Apple Developer $99/yr deferred to V1.5 |
| E7 | Titles/notes/calendar content never leave device for analytics, crash reports or recordings | §10 | An event takes no text (`Properties`), and neither does a log line (`LogFields`), because the last lines go into a crash report |
| E8 | Restore on new phone: tasks, settings, push history | §6 F11 AC | Cloud sync is V1 scope, not V2 (reinforced by iOS in §14a) |

---

## 1. Stack — decision table

Where a row names a [decision](adr/README.md), the reasons and what was rejected are there.

| Area | Choice | Why (one line) | Rejected |
|---|---|---|---|
| Language | Kotlin everywhere; Swift only for iOS widgets/Live Activities | One language for core + lead platform; Apple mandates Swift for WidgetKit | Flutter/Dart, RN (native panel anyway; abandons Compose direction) |
| Shared core | **Kotlin Multiplatform** | [Decision 1](adr/0001-kotlin-multiplatform.md) | |
| UI | **Jetpack Compose** (Android) / **Compose Multiplatform** (Mac, see [mac](mac/README.md), and iOS later) | §11 rule 5: surfaces share components; one row composable serves app, panel, Mac and later iOS | XML views, SwiftUI for main screens |
| Design system | Material 3 + Material You dynamic color (API 31+), brand fallback | §8 | Custom DS from scratch |
| Local DB | **Room 3** (`androidx.room3`) | [Decision 4](adr/0004-room-3.md) | |
| Prefs | DataStore (KMP) | Settings + wording mode + day boundary | SharedPreferences |
| Navigation | Navigation 3 (JetBrains' multiplatform build) | [Decision 7](adr/0007-navigation-3.md) | |
| Drag to re-rank | `sh.calvin.reorderable` | Rows that move while the finger does, and a list that scrolls at its edges | Our own on `detectDragGesturesAfterLongPress` (a lot of code for the same) |
| Time | kotlinx-datetime | All day-boundary/TZ math in shared, testable code | java.time directly in shared code |
| Networking | Ktor client | KMP-native; for the sync | Retrofit (Android-only) |
| DI | Koin (or manual DI in core) | Lightweight, KMP-compatible | Hilt (Android-only, blocks shared modules) |
| Background work | WorkManager (sync, watchdog) + AlarmManager `setExactAndAllowWhileIdle` (reminders, day boundary) | E3, decisions [12](adr/0012-one-alarm.md) and [13](adr/0013-exact-alarm-permission.md) | |
| Auth | **Supabase Auth** — Google provider (V1) + Apple provider (V1.5) | Free (50k MAU), both providers, pairs with the backend | Firebase Auth (equally capable; lost with the backend), hand-rolled OAuth |
| Sync backend | **Supabase** (Postgres) over plain HTTP with Ktor, behind our own `SyncClient` interface. The app needs six requests, and `supabase-kt` 4 is an alpha | Decisions [2](adr/0002-supabase.md) and [17](adr/0017-sync.md) | |
| | ↳ Free-tier pause mitigation | Supabase pauses a free project after [7 days with little activity](https://supabase.com/docs/guides/platform/free-project-pausing) → a ping every 4 hours from GitHub Actions, until real traffic exists | — |
| Calendar | The calendar store of Android, behind the port `PhoneCalendar` | [Decision 16](adr/0016-phone-calendar.md) | |
| Ranking | Fractional indexing (LexoRank-style string keys) | Drag = 1 row update, syncs without reindex storms | Integer positions |
| Analytics | **PostHog** | [Decision 31](adr/0031-posthog.md) | |
| Feature flags | **PostHog**, only to turn a part off | [Decision 21](adr/0021-remote-stops.md) | |
| Session replay | **Microsoft Clarity**, with every text hidden, only after a yes of its own | [Decision 20](adr/0020-hidden-recordings.md) | |
| Crash | Firebase Crashlytics | [Decision 15](adr/0015-crash-reports.md) | |
| CI/CD | GitHub Actions; a release for each merge until Google Play | Solo-dev automation; the debug app of every build can be downloaded | Bitrise |
| Lint/format | ktlint + detekt + Compose rules | Boring consistency | — |

### Considered & rejected: React Native (decided 26 Oct 2026, owner-confirmed "Kotlin final")

Market-checked before deciding: RN holds ~35–42% of cross-platform apps but Flutter leads the category, and KMP is the fastest-growing option (≈7%→23% in 18 months; Netflix/McDonald's/Cash App in production). Compose Multiplatform iOS is stable since 1.8.0 (May 2025). RN is *achievable* for Questline — nothing hard-blocks — but the effort lands wrong:

- The differentiating ~60% (overlay panel + foreground service, exact alarms/rollover, widgets, Live Activities) is native Kotlin/Swift in every stack; RN only adds a JS bridge between us and that code.
- An RN-rendered panel needs the JS engine resident inside the always-on service — RAM/battery cost on the 6 GB target devices and JS warm-up against the <200 ms open budget (E1).
- RN's payoff (skip learning Kotlin) solves a problem the owner doesn't have (Kotlin backend dev); KMP instead lets shared Kotlin reach a future Ktor backend.

---

## 2. Module map (Gradle, KMP)

```
questline/
├── core/
│   ├── model      # pure data classes: Task, Tier, PushEvent, EventItem, Settings
│   ├── rules      # THE product: escalation, rollover, catch-up, streaks,
│   │              # free-time calc, Main Quest cap, quick-add parser. Pure Kotlin, no deps.
│   ├── data       # Room DB, DAOs, repositories, DataStore
│   ├── sync       # pull, merge by field, push; ports for the server and for the phone's rows
│   ├── connect    # reads other services with the user's own token; port for the token store
│   ├── analytics  # events from what the rules decided, never with text; port for the vendor
│   ├── logging    # Logger interface; androidApp binds the implementation
│   ├── notices    # says what is due and sets the one alarm; ports for the phone
│   ├── testing    # repository without a database, clock that a test moves; only for tests
│   └── words      # copy keys → Gen Z / Classic strings (one map per mode per locale)
├── feature/       # shared Compose UI (screens + components)
│   ├── components # TaskRow, TierList, ProgressRing, QuickAdd, sheets — shared app↔panel
│   ├── prompts    # what happens to a task and is said about it, for the app and the panel:
│   │              # Undo bar, push confirm, Final Boss, date picker
│   ├── shell      # tabs and navigation
│   ├── panel      # what the edge panel shows; androidPanel owns its window
│   ├── inbox      # what waits in other services, until the user decides
│   ├── details    # everything about one task, above the tabs
│   ├── today / vault / upcoming / rituals / onboarding / settings
├── androidApp/    # activity, DI wiring, share-to-app, the app tests
├── androidPanel/  # overlay service, handle window, panel window, panel health
├── androidSystem/ # alarms, notifications, boot receiver, the phone's calendar, background sync
├── androidUpdate/ # brings each new release on the phone, not for Google Play
├── macApp/        # the Mac app: the notch, the window, the menu bar, its own updater
├── benchmark/     # speed tests of the panel and the start, writes the Baseline Profile
└── iosApp/        # V1.5: CMP shell + Swift widgets/Live Activities target
```

Dependency rule: `rules` depends on `model` only. Surfaces talk to the repositories and never to the database. The modules alone don't hold that line, because the features depend on `core:data`: the DAOs and the entities there are `internal`, so no other module can see them.

### The tables

[db/erd.md](db/erd.md) has them, with every index and why it is there.

`tier ∈ {MAIN, SIDE, BONUS}`. Priority = (tier, rank). Bonus never escalates (`rules` refuses to increment pushCount for BONUS; untouched 3 days → Vault, per spec §5).

---

## 3. Rules engine (`core/rules`) — the most-tested code in the repo

Pure functions, no clock/DB access (both injected). There is one door for every change:

- `decide(state, command, context)` answers a command with effects. It saves nothing and shows nothing itself. Push, rollover and the rest behind it are `internal`.
- `undo(before, effects)` gives the effects that take a decision back, and `undoStillFits` says whether that would lose something newer.
- What a screen only reads has a function of its own, such as `streak`, `freeTime`, `upNext`, `agenda` and `parseQuickAdd`.


- Table-driven tests mirror the spec tables 1:1 (§5 push matrix, §6 F3 parser grammar, catch-up single-escalation rule, recurring-never-escalates, Bonus freeze rule).
- Rollover is **idempotent and keyed by date**: `lastRolloverDate` guard, so alarm + lazy-on-open + sync races can't double-escalate (risk #7).
- All "today" logic uses user boundary + phone TZ (risk #9); DST/TZ-change test fixtures required.

---

## 4. Panel (androidPanel) — the hard part

### 4.1 Architecture
- **Foreground service** (`specialUse` FGS type, verify policy) owning two overlay windows (`TYPE_APPLICATION_OVERLAY`):
  1. **Handle window** — few-dp always-on strip; the only touchable region; moves/resizes per settings.
  2. **Panel window** — added and **pre-composed** at service start, then hidden with `GONE`, so open = show + animate, not inflate.
- Panel hosts a `ComposeView` (needs Lifecycle/SavedStateRegistry owner shims — known pattern). Renders the same `TaskRow`/`TierList` composables as the app. Sheets and dialogs need an activity, so the panel draws the questions inside itself; menus work.

### 4.2 Hitting <200 ms (E1)
- The panel is composed once, when the service starts, and then only hidden. Opening it makes its window visible, and that waits for neither the disk nor the network. Beside it, each opening tells the rules that the user is here (`OpenApp`), which reads and writes the database.
- `benchmark` pulls the panel out by its handle and measures `panel_first_frame`, from the first touch that shows the window to its first frame. Budget: 120 ms p50 / 200 ms p90 on a Pixel-a-class device. Run it with `./gradlew :benchmark:connectedBenchmarkReleaseAndroidTest`.
- `StartSpeedTest` in the same place measures a cold start, up to the first frame and up to the moment when the tasks are on the screen (`timeToFullDisplayMs`). There is no budget for it: an emulator spends most of that time on starting the process.
- Both run on a day with ten tasks. The p90 comes from the `runs` in `*-benchmarkData.json`.
- To see whether a change made something slower, run the test before and after it on the same machine. Numbers of another machine, or from before the ten tasks, don't compare.
- `./gradlew :androidApp:generateReleaseBaselineProfile` writes the Baseline Profile again (`WriteBaselineProfile`). Only the plain start goes into `startup-prof.txt`. Do it before a release, and after a big change to the start of the app or to the panel.
- None of this runs in CI, which only builds it. The numbers of an emulator on a shared machine jump too much to stop a PR with.
- A finished task stays in the database for good, so `tasksInUse` leaves out what was closed before the last rollover. Reading the tasks then costs the same after years. The closed days are still read in full, one small row each.

### 4.3 Gesture
- The handle's strip is excluded from the Back gesture (`systemGestureExclusionRects`, Android 10+).
- A swipe must travel 24 dp inward to open the panel. The strip of the handle takes every touch, because an overlay can't hand one back to the app below. So a shorter swipe and a scroll along the edge do nothing there.
- Panel follows finger during drag (window translate), release animates 250 ms.
- A swipe out from inside closes it: after 24 dp, or at once with a throw. It follows the finger too.
- Config guard: handle placement clamped to 15–85 % vertical (keeps out of back-gesture corners).

### 4.4 Survival (risk #4)
- `START_STICKY`, and `PanelStarter` for `BOOT_COMPLETED` and `MY_PACKAGE_REPLACED`.
- `PanelCheck` (WorkManager, every 15 min): starts a missing service again. When Android refuses that, the next start of the app does it.
- `PanelLife` keeps a mark on disk while the panel runs. A mark that is still there at the next start means that the phone ended it. A restart of the phone, an update, a crash and a user who ended the app by hand are told apart from that. Before Android 11 the phone doesn't say why an app ended, so nobody is blamed there. A panel that is still away five minutes after a restart, and only comes back with the app, counts as ended by the phone.
- After Force stop, or Stop under Active apps, the panel stays away until the user opens the app.
- Every problem is a `panel_health_issue(reason, device_brand)`, and `start_refused` is sent once until the panel runs again. Today shows a line when the user has to act: no permission, or the panel came back only because the app was opened. It also says when we turned the panel off ourselves ([flags.md](flags.md)), where the user can only wait.
- Panel health in Settings shows the battery limit and the steps for the brand (`PhoneBrand`, `PanelTexts.batterySteps`), and opens the app's page. The steps still need a look on real phones.

### 4.5 Hide-in rules — honest limits without Accessibility (E5)
- Keyboard open: the handle's window reads `ime()` visibility (API 30+). Android only sends it to a window with `FLAG_ALT_FOCUSABLE_IM`, and that flag also puts the keyboard above the popups of the app in use (spelling, cursor handle). So the flag is only there while the keyboard is closed. While it is open, `KeyboardWatch` asks `currentWindowMetrics` every 300 ms until it is gone, but not while the screen is off, and it gives up on a phone that never answers. It watches with "Hide with keyboard" off too, because the handle then moves up above the keyboard. Below Android 11 the keyboard isn't watched. Tried on Android 17 and on a Galaxy S25; Xiaomi still to be tried.
- Full-screen app: the same insets say whether the status bar is there (API 30+). Below Android 11 the handle always stays. Chosen apps would need the UsageStats permission, so they are not in V1.

### 4.6 Share-to-app and copy-to-app
```
Chrome, WhatsApp ─ share ─► ShareActivity ─► readShared() ─► quick-add sheet ─► Quests ─► back in that app
                            (see-through)    title + notes    the user can edit

copied text ─ button, ⌃⌥V ─► readMessage() ─► quick-add form ─► TitleWriter ─► a better title, or none
                             fixed rules      at once           model on the device
```

- `readShared` (`core/rules`) takes the subject as the title and the text as the notes. Without a subject it is a message, for `readMessage`: the first sentence that says something is the title, or a later one that asks for something until a day. A day, a time, "urgent" and a link of work become words of the quick add behind it.
- The rules fill the form at once. The model only writes the title, and never a day or a time ([decision 26](adr/0026-titles-by-the-device.md)). Its answer comes too late for a title that the user already changed. On the phone, `TitlesIfAllowed` (`core/data`) stands in front of the model: it is silent while the usage isn't shared, and for a month after a "Not now".
- A link opens on a tap in lists and in the details: titles, notes and steps (`linksIn` in `core/rules`, `withLinks` in `feature/components`). Only `http`, `https` and `www.` count. Inside a field that is being typed in, a tap moves the cursor. A text with a link has an edit button, because a tap may reach nothing but the link. In Final Boss and in the question before a push, a title is plain text. `linksIn` is the only rule for what a link is, so `readMessage` uses it too.
- Notes have a field of their own in every quick add: in the app, in the panel and in the notch. No word of them is taken for a day or a tier.
- No word of a title is taken for a day or a tier (`QuickAddInput.plain`), or "Sale tomorrow!" would become a Main Quest for tomorrow. What the user types after it counts as always.
- Any app can send anything here, so the text is cut to the limits of a task, and control characters go. The server would refuse them, and the whole backup with them.

---

## 5. Sync & auth

- **Local-first**: Room is truth; UI never waits on network. Sync engine ships V1 (E8).
- **Model**: works like a git push ([decision 17](adr/0017-sync.md)). The phone pulls, merges by field against the last synced row, and pushes. The server refuses a push from a phone that is behind. Deletes are tombstones, and `PushEvent` log is append-only (push history must survive restore per §6 F11 AC). There is one exception: when the other phone's place for a task wins, or both phones rolled the task over, this phone's own line about that rollover is really removed, because that push never happened.
- **What syncs**: tasks, checklist, push events, closed days, settings, the inbox. **What never syncs**: the tokens for other services, calendar events, which calendars are shown, whether the panel is on, whether usage is shared, whether the screens are recorded, whether the first pages were seen, when the user refused the model for titles, which line about reminders was closed, and the last day on which an opening was counted. The text of a deleted task is removed from the server. The empty row stays for good ([decision 17](adr/0017-sync.md)).
- **What is a change**: a row that differs from `sync_base`, its last synced version. No clock and no list of changes is needed for that.
- **Who wins when both phones changed one field**: the phone on which the user changed that row later. So a title from 11:00 loses against one from 10:00 when the other phone also got a note at 12:00. The details:
  - The day, the tier and the place of a task have a time of their own (`placedAt`). An edit and a rollover leave it alone, so a phone that wakes up late never takes a decision back.
  - Of two records of the same day, the one with more done stays.
  - A day that is later than tomorrow comes from a wrong clock and is ignored.
  - For settings, the server wins. The list of muted notifications is merged one by one.
- **A row that this app can't read** (from a newer version) stops the sync with "update the app". Nothing is lost on either side. A whole kind of row that it doesn't know waits aside instead ([decision 28](adr/0028-inbox.md)).
- **Server schema** (`supabase/migrations`): `sync_row` holds one JSON body for each task, checklist item, push, day, inbox item and the settings, `sync_head` counts the pushes of a user. Row Level Security `user_id = auth.uid()` so each user can only ever read/write their own rows — enforced by the DB itself, not app code.
- **Auth**: Credential Manager (Android) or the browser (Mac) → Supabase Auth Google provider. V1.5 adds Apple provider + account linking. The calendar needs no login ([decision 16](adr/0016-phone-calendar.md)).
- **A repeating task** that leaves with "Only this one" moves on to its next day itself. A new row for that day would be a second one, when another phone finishes the task at the same time. For the Vault, a copy without the repeat stays behind. "All of them" is also the end of a next one that another phone made in the meantime (`endOfSeries` in `core/data`).
- **When it syncs**: when the app opens (the day waits for it at most 3 seconds), 2 seconds after a change (`SoonSync`, waits for a network), and about every 15 minutes (`RegularSync`), so that reminders fit even when nobody opens the app. While the list is on the screen, and on a Mac while a display is on, `Backup.follow` asks every few seconds whether another device pushed something ([decision 27](adr/0027-live-sync.md)).
- **The login on the phone** (`account.xml`): encrypted with a key that never leaves the Android Keystore (`KeystoreLock`), not in the backup of the phone, and never in a log. When the key is gone, the user is signed out and keeps all tasks. The access token lasts an hour. `Account` renews it, one call at a time, because the server ends a login whose refresh token is used twice.
- **Sign-in**: Google's own sheet (Credential Manager) gives a token, and Supabase checks it. Google gets the hash of a random number and Supabase the number itself, so a stolen token is no use alone. The Mac uses the browser and the Keychain instead ([decision 24](adr/0024-mac-login-and-updates.md)).
- **Another account** on a device that has tasks: the app asks first, because the tasks go into that account too. A no leaves the old login as it was.
- **Sign-out** asks whether the tasks stay on this phone. They are removed only after a backup that worked. When something changes after that backup, there is one more, and after three tries nothing is removed. After the end of the login no backup can work, so a second question says how many tasks are only here (`Storage.tasksNotBackedUp`). Only its "Remove for good" passes `evenIfOnlyHere` to `Storage.erase`. Google's sheet asks for the account again next time. **Delete account** removes the login and all rows on the server, and the tasks on the phone stay.
- **A new phone** goes on with the last day of the backup. The days since then are closed, and Catch-up comes as after a break.
- **When the server ends the login**, the app says so and keeps all tasks. Without a network it stays signed in.
- **Free-tier keep-alive**: `keep-server-awake.yml` calls `ping()` every 4 hours from GitHub Actions, until real traffic exists. A free project pauses after [7 days with little activity](https://supabase.com/docs/guides/platform/free-project-pausing). The app keeps working then, only the sync fails. GitHub [stops a schedule](https://docs.github.com/en/actions/reference/workflows-and-actions/events-that-trigger-workflows) after 60 days without activity in the repo, so the workflow then has to be turned on again.
- Export: Settings → Data writes a CSV of the tasks (for a spreadsheet) or a JSON of every row that a backup has. The system screen asks where the file goes, so the app has no storage permission. The JSON uses the row format of the sync, and `format` goes up when an old reader would misread it.
- **Other services** ([decision 28](adr/0028-inbox.md)): `Connections` (`core/data`) asks each connected service through its `Connector` (`core/connect`) and writes the inbox. One item without an answer doesn't stop the others. The tokens are in `StoredConnections` (encrypted in the same way, with a key of its own) and `ConnectionsInKeychain`, and nowhere else.
- Delete account: Supabase purge (cascade delete by user_id) + sign-out, typed confirmation (spec §6 F11). The tasks on the phone stay.

## 6. Calendar

```
Google's app, Outlook, ... ─► Android's calendar store ─► PhoneCalendar ─► CalendarFeed ─► Today, panel, Lock in, Upcoming, Settings
                                       └── "something changed" ──────────────────┘
```

- `PhoneCalendar` (`core/data`) is the port. `CalendarOnPhone` (`androidSystem`) reads Android's store with `READ_CALENDAR`.
- `CalendarFeed` holds the events from yesterday to 9 days ahead. It reads again when the store changes, on every return to the app, and once an hour.
- The rules for Up Next, all-day events and free time are in `core/rules`, and know nothing of Android.
- **A calendar that can't be read never looks like a free day.** `CalendarSnapshot` is `Off`, `Reading`, `Broken` (no permission, or no calendar on the phone) or `Connected`, and only `Connected` gives a free time.
- The user picks the calendars. At first it is the main one of each account (`IS_PRIMARY`). A calendar that is only on the phone can be picked too.
- Lock in and Upcoming list the events of a day (`eventsOn`). They have no card and no checkbox, so nobody takes one for a task. Upcoming shows them for a week, between the heading of a day and its tasks, and says so on later days.
- An event becomes a task only by the user's own tap. "Add prep task" makes a main task on the day of the event, with its id in `linkedEventId`. **The task then holds the title of the event**, and is synced like every other task.
- "Turn into task?" stands at an event that `soundsLikeTask()`: nobody else is invited, and the title starts with pay, call, submit, buy or book. After a No, or any answer to an event that doesn't repeat, `CalendarSettings.asked` holds its id, so nobody is asked twice. After a yes to one that repeats, it holds only that day (`EventDay`), and the next day asks again. The answers stay on the device, because an event has another id on each one.
- Events themselves are not stored, not synced and not in any log or analytics event. The one way out is a task that the user made from one.

## 7. Notifications & day lifecycle plumbing

- Channels per type (7 from §9) → per-type toggles map to channels; the ceiling of 6 a day is in `rules` (`fitInto`), and notifications close together make one sound (`core/notices`).
- Reminders + day-boundary rollover: exact alarms; reschedule on boot/TZ change/settings change.
- `rules.agenda(state, now, calendar)` lists every notice with its time. `core/notices` `NoticeEngine` says what is due and sets **one** alarm for what comes next, because any change of a task can move all that follows. `androidSystem` holds the Android side: alarm, channels, buttons, permissions.

```
task or meeting changed · alarm rings · boot · update · clock or time zone changed · permission given
                                   │
                                   ▼
                          NoticeEngine.tick()
                 agenda ─► due since the last alarm? ─► Notifier
                        └► next one ─────────────────► AlarmClock
```

- The alarm is never set later than the next day boundary, so `tick()` also turns the day (`Command.StartDay`) with the app closed. `DAY_OPENED LATE_S=…` in the log tells how late it was.
- `DayCheck` (WorkManager, every 6 hours) calls `tick()` too. Android deletes the alarms when the user takes the permission back, and sends no broadcast then.
- `CalendarCheck` (WorkManager with a content trigger) calls `tick()` when the calendar changes, also with the app closed. It is only there while the notice before a meeting is on.
- Exact alarms use `SCHEDULE_EXACT_ALARM`, which the user has to give. Google Play keeps `USE_EXACT_ALARM` for alarm clocks and calendars. Without it the alarm still comes (`setAndAllowWhileIdle`), only later.
- `NoticeCare.problems` is the line on Today about reminders that can't ring or can be late. When the user closes it, `closedNoticeProblem` keeps it away on this device. The mark goes when a look at the phone finds that the problem is over.
- A button of a notification can't say that something went wrong. When its command fails, the app says so at the next look (`Surface.canSpeak`).
- The file `notices` holds what was said, the meetings too, what was still to come, and each snooze with the time that its task had then. The backup leaves the file out.
- Only an open reminder of the last five minutes silences the next reminder. A meeting that was added at short notice is said once, right away.
- **What is said besides reminders**: Lock in (wake + 30 min), Wrap-up (sleep − 1 h), Final Boss (at wake), before a meeting (10 min, **off** at first), calendar stopped (at wake, every day until it is back), panel stopped (once in 24 h). Each has a switch in Settings and its own Android channel, and none comes in the night or long after its time. While the user has the app in front (port `AppInFront`), none of the nudges comes, and one that was said goes away when its time is over: Lock in, Wrap-up, Final Boss, calendar and panel stopped. The screen says the same.
- **12 or 24 hours**: the port `DeviceClock` holds the setting of the device. The apps give it to `QuestlineTheme` and the engine to its cards, and `core/words` writes the time (`LocalTime.text(style)`). A view model never holds a time as text, so a change of the setting shows at once. Android sends it as `TIME_SET`, and both apps read it again when the user comes back.
- **At most 6 a day** (`Thresholds.noticesPerDay`). Reminders and the notice before a meeting always come. A reminder counts towards the 6, the notice before a meeting doesn't, or a day full of meetings would have no room for the evening. After 3 days without the user, only these two are left.

## 8. Testing & quality gates

| Layer | Tooling | Gate |
|---|---|---|
| rules | JVM unit, table-driven from spec tables | 100% of spec rows green; mutation-resistant (fail on table edit) |
| parser | JVM unit incl. Hinglish-ish inputs | §6 F3 grammar table green |
| UI components | Paparazzi screenshots (row states, badges, both wording modes, 200% font) | No unreviewed diffs |
| What a screen does | Compose UI tests on the Mac (`macosTest` of the features) | Green in CI |
| Accessibility | Google's Accessibility Test Framework in the app tests (`enableStrictChecks`), on Android 14 or newer. It checks contrast, touch targets and names. Covered: the four tabs in dark and light, the details of a task and the first pages in dark. **Not covered, look by hand:** the rituals, Catch-up, the quick-add sheet, the dialogs, the inbox and the panel | No finding |
| Panel perf | Macrobenchmark (open latency), Baseline Profiles | p90 <200 ms |
| E2E happy paths | App tests in `androidApp/src/androidTest`, on the real window, database and panel ([decision 19](adr/0019-no-maestro.md)). `TestRunner` gives them files of their own, so they don't touch the tasks on the phone | Green on the emulator before every PR. CI only builds them |
| Release | crash-free ≥99.5%, `panel_health_issue` rate by brand | Spec §13 exit criteria |

## 9. CI/CD & environments

- **GitHub Actions** (`build.yml`), for every PR and every push to `main`, except when only texts changed (`docs/` and Markdown):
  - Style (ktlint, detekt also with types) and lint
  - Unit tests, on the JVM and on a Mac, and the minimum of 85% coverage for `core:rules`
  - The pictures of the screens, the release app (with a made-up `google-services.json`), the app tests and the speed test (built, not run), the Mac app, and the shared code for iOS
  - The migrations of the server on a real Postgres
  - A changed database whose schema in `core/data/schemas` wasn't committed fails the build
  - Its jobs run next to each other. Each one keeps what Gradle built on `main` and starts from that, so a PR only builds what it changes
  - They run on Blacksmith's machines while its free minutes last, and on GitHub's otherwise ([decision 35](adr/0035-blacksmith.md))
- **Build types**: `debug` and `release`. No key is in the repo. Those of a release are in the environment `release` on GitHub, which only `main` may use.
- **Releases**: until the app is on Google Play, every merge that changes the app becomes a release on GitHub (`release.yml`), and the apps install it by themselves ([releases.md](releases.md), decisions [22](adr/0022-updates-by-itself.md) and [36](adr/0036-release-on-merge.md)).
- **Versioning**: the number of the release is the `versionCode`, and the name goes up by the kind of the merged branch, as in 1.4.0 for a `quest/`. A later start on Google Play has to go on above the last release.
- **The oldest Android is 8** (`minSdk` 26), because kotlinx-datetime needs `java.time`.
- **Planned, not there yet**: Google Play with its internal and closed tracks, a `beta` build type, and secrets through GitHub's OIDC.

## 10. Milestones

| M | Scope | Proves |
|---|---|---|
| M0 | Repo scaffold, modules, CI, detekt, Supabase project + keep-alive cron | Build pipeline |
| M1 | `core/model` + `core/rules` + full rule test suite + parser | The product logic, before any UI |
| M2 | Room + repos + Today/Vault/Upcoming/Settings screens (app only) | Usable offline todo app |
| M3 | **Panel**: service, handle, overlay Compose, <200 ms benchmark, spike S1 | The differentiator |
| M4 | Calendar connect + classification + Up Next + free time | Read-only context |
| M5 | Supabase auth + sync + restore-on-new-phone; PostHog + Clarity SDKs | E8 |
| M6 | Notifications, exact alarms, rollover/catch-up end-to-end, Panel health | Day lifecycle with app closed |
| M7 | Onboarding, celebrations, wording toggle, accessibility blockers (§8), internal alpha | §13 alpha exit |

## 11. Spikes & open engineering questions

- [ ] **S1** — IME-insets visibility for overlay windows across OEMs (drives §4.5). Tried on a Galaxy S25; a real Xiaomi is still to be tried.
- [ ] **S2** — Compose-in-overlay memory/jank on 6 GB device; fallback = hand-rolled View list for panel rows only. On the emulator (Android 17) the panel added no measurable memory, and nothing piled up after 30 openings and 10 times off and on. A 6 GB phone is still to be tried.
- [x] ~~**S3** — `supabase-kt` fitness~~ → plain Ktor. The version for the new package name is an alpha, and the app needs only six requests.
- [ ] FGS `specialUse` policy acceptance on Play (declare in listing) — verify current policy at M3.
- [x] ~~Analytics vendor~~ → PostHog + Clarity + Crashlytics (owner, 26 Oct).
- [x] ~~Room vs SQLDelight~~ → Room (owner-confirmed via discussion, 26 Oct; swap contained in repository layer if KMP support disappoints).
