# Questline on the Mac: plan

**Status:** the owner chose all three suggestions (section 11) on 28 December 2026. The steps M1 to M6 are built, M7 is not (section 8).

Move the pointer into the notch, and the day opens out of it. Move away, and it is gone. It is the edge panel of the phone, at an edge that most new MacBooks have.

**A Mac without a notch gets less.** A Mac mini, an external display or a [MacBook Neo](https://www.ifixit.com/Device/MacBook_Neo) has no hover and no ears there, only a card at the top middle, opened by the shortcut or from the menu bar.

![The states of the notch](notch-designs.png)

These are pictures of a running trial with sample tasks, not drawings. The rows, the ring, the meeting and the quick-add are the components of the phone app.

## 1. What the trial showed

The trial ran on a MacBook Pro (M3 Pro, macOS 26.3, notch of 185 × 32 points) with a second display.

| Question | Answer |
|---|---|
| Does the shared code run on Apple silicon? | Yes. All 20 modules in `core` and `feature` compile for `macosArm64` after four small changes to the build |
| Do the libraries support it? | Yes, all 15 that were checked: Compose, Room, DataStore, Ktor, Koin, Navigation 3 and the rest |
| Can Compose draw into the notch? | Yes, in an `NSPanel` above the menu bar, with a transparent background |
| Does it take the focus from the other app? | macOS still names the other app as the front one while the panel takes the keys |
| Is it fast? | First frames 4 to 29 ms after opening |
| What does it cost while closed? | 0% CPU, 98 MB of memory. The program is 36 MB |
| Does typing work? | Yes, `Pay rent tmrw 9am !` and the parser reads it. Only plain keys, see section 7 |
| Is Xcode needed? | Not for the trial. The compiler only wants to read its version, and that check can be turned off |

**Not tried in the trial:** login, calendar, notifications.

## 2. What others do

The code or the description of six open source apps was read. The licence decides what we may do with it: **MIT may be used with its notice, GPL is only for learning, and no licence means no use.**

| App | Opens by | Good idea | Do we take it? | Licence |
|---|---|---|---|---|
| [boring.notch](https://github.com/TheBoredTeam/boring.notch) (11.7k stars) | Hover, 0.3 s | Haptic tick, hiding from screen recordings, one window for each display | The tick, while a task is dragged. macOS no longer allows the hiding (section 3). Only the display with the notch has a window | GPL-3 |
| [Atoll](https://github.com/Ebullioscopic/Atoll) | Hover | Small live facts beside the closed notch | Yes, the ears | GPL-3 |
| [NotchDrop](https://github.com/Lakr233/NotchDrop) | Click, and it grows a little on hover | The small growth says "you can open me" | No. It opens after 120 ms, so nobody would see it | MIT |
| [DynamicNotchKit](https://github.com/MrKai77/DynamicNotchKit) | The app decides | The shape with round shoulders, and a floating card where there is no notch | Yes, both | MIT |
| [notch-todo](https://github.com/aneeshkaravadi/notch-todo) | Hover | Esc and a click elsewhere close it. The middle of the menu bar works on a Mac without a notch | The first, yes. The second only by shortcut (section 3) | MIT |
| [TasksInNotch](https://github.com/cucumber-sp/TasksInNotch) | Hover shows the count, a click opens | Opening puts the cursor into the field | No. The first letter opens the quick-add, and the arrows go through the rows | None found |

Paid ones, from their own pages and comparisons: NotchNook (file tray, calendar, to-dos), [Alcove](https://tryalcove.com), Droppy, [NotchyTask](https://www.notchytask.dev/) and [Notchable](https://notchable.com/) (tasks with AI).

**What their users complain about** (issues of boring.notch, those with the most votes first):

1. The panel [wobbles](https://github.com/TheBoredTeam/boring.notch/issues/364) when it opens and closes
2. It should go away in full screen apps and on external displays
3. In full screen, the hover fights with the menu bar that macOS slides in
4. It opens on the wrong display, or closes while in use

**What none of them has:** a ranked day, a price for pushing a task, and the same list on the phone. That is ours.

## 3. How it behaves

```
             pointer in the notch, 120 ms
 ┌────────┐ ─────────────────────────────► ┌────────┐  something typed, ┌────────┐
 │ CLOSED │                                │  OPEN  │  or a question    │ PINNED │
 │  ears  │ ◄───────────────────────────── │        │ ────────────────► │        │
 └────────┘   pointer outside for 350 ms   └────────┘                   └────────┘
   ▲    │                                                                   ▲  │
   │    └───────────────── shortcut, until the pointer was inside ──────────┘  │
   └────────────────────── Esc, click elsewhere, shortcut ─────────────────────┘
```

| Rule | Why |
|---|---|
| It doesn't open while a mouse button is down | Dragging a window to the top must not open it |
| Leaving counts from 10 points outside the panel | A hand is never exact |
| It stays open while something is typed or a question waits. An open menu doesn't hold it | Losing typed text or an answer is the worst that can happen. A menu loses nothing |
| Typed text is kept when a click elsewhere or the shortcut closes it | The phone panel does the same |
| Off in full screen apps, with a switch | Complaints 2 and 3 |
| Only on the display with the notch. A shortcut opens it on any display | Complaints 2 and 4 |
| Without a notch: a floating card at the top middle, by the shortcut or "Open my day" in the menu bar | A hover zone there would cover the menus of other apps |
| Reduce Motion: it fades and doesn't grow | Accessibility |
| The hover alone doesn't take the keyboard. A click in the panel or on the closed notch does, and so does the shortcut. When the pointer has opened the panel, the shortcut takes the keyboard first, and closes the panel the next time | A pointer that rests in the notch must not catch what is typed for another app |
| Esc closes only what is on top: menu, question, quick-add, panel. **It throws the typed text away** | It is the key for "no". The back gesture of the phone is used by accident more often, so it closes the panel and keeps the text |

**Not hidden from screen sharing:** from macOS 15 on, the system ignores the setting that a window has for it (`sharingType`). A switch would promise something that it can't keep. Sharing one window instead of the whole display keeps the notch out.

**Full screen without a permission:** macOS doesn't tell one app about the full screen of another. But the Dock has a window on each display that isn't in full screen, and the public list of windows shows it.

**Opening:** the black shape grows out of the notch in 250 ms, and the content fades in during the second half. There is no bounce (complaint 1). One number from 0 to 1 drives it all, as `PanelState.openness` does on the phone.

## 4. Design

The phone's design system stays: colours, the five text sizes, the 4-point grid, tiers, words, cheers. Only this is new:

| Token | Value | Why |
|---|---|---|
| Notch black | `#000000`, also in the light theme | It has to melt into the real notch |
| Shape | Round shoulders and round bottom corners that grow while it opens (`NotchPlace.kt`) | It looks like one piece with the notch |
| Row height | 44 on the Mac, 56 on the phone | A pointer is more exact than a finger |
| Hover | The row gets lighter and shows its buttons | The phone has no hover |

**Closed ("ears"):** the ring with done/total on the left, the time to the next meeting on the right. It needs about 95 points of the menu bar on each side, so it has a switch. macOS doesn't know about the ears: what an app with many menus has there is covered, and a pointer on its way to it opens the panel.

**Open:**

| | 2A wide, 720 × 372 | 2B tall, 440 × 580 |
|---|---|---|
| Covers | 18% of the screen | 17%, but down to the middle of the work |
| Way of the pointer | Short, all of it is near the notch | Long to the last row and to the add button |
| New code | A layout with two columns | None |

**Suggestion: 2A.**

**A pointer and a keyboard instead of fingers:**

| Phone | Mac |
|---|---|
| – | ↑ and ↓ go through the rows, and on from a row that was clicked |
| Swipe right: done | Click the circle, or Space |
| Swipe left: push | Button on hover, or ⌥→. → alone does nothing to a task, because it is hit by accident too easily |
| Tap on a task: details | Click, or Enter. In the notch both open the window |
| Hold and drag, with a tick for each task passed | Drag right away, with the same ticks on a trackpad, or ⌥↑ and ⌥↓ |
| Three dots | Also a right click, or a click with ⌃ |
| Tap on Push in a question | Enter. Esc keeps the task |
| Pull the handle | Hover, or the shortcut (⌃⌥Q. macOS uses ⌃⌥Space itself, to change the keyboard language) |
| Select a text, then "Add to Questline" | Copy it, then ⌃⌥V |
| Add notes button | The same button, or Tab in the title |
| Add button in the notes | The same button, or ⌘Enter |
| Add button | Just type: the first letter opens the quick-add |

A key that is held down acts once, so nobody ticks a whole list. Together with ⇧, ⌘ or ⌃, the keys of the rows do nothing. In the search of the Vault, Enter goes back to the rows. Lock in, Wrap-up and Catch-up have the same keys.

## 5. What is shared

```
                core (rules, data, sync, words, …)          no change
                              │
                feature/components  (rows, ring, chips)     + hover, + row height
                              │
           feature/panel: DayList, PanelState, prompts      split out of PanelScreen
              ┌───────────────┴────────────────┐
      PanelScreen (phone, side)        NotchScreen (Mac, top)          new
              │                                │
        androidPanel                    macApp (window, hover,         new
        androidSystem                   login, calendar, notices)
```

- 16,400 lines are shared code today, and 3,600 are Android only. The Mac needs its own version of the second part, not of the first
- `DayList` comes out of `PanelScreen`, so that the phone and the notch draw the same list
- The hover is a pure function: `NotchIntent.next(state, pointer, time)`. It lives in shared code and gets a table of tests, like the rules do
- Each port that Android fills today gets a Mac side:

| Port | Android | Mac |
|---|---|---|
| Storage, settings | Room, DataStore | The same, in `~/Library/Application Support/Questline` |
| Calendar | `CalendarContract` | EventKit |
| Notices, alarm | `AlarmManager`, notifications | `UNUserNotificationCenter` for the notifications, and a wait of our own for the alarm ([decision 25](../adr/0025-around-the-mac.md)) |
| Login | Credential Manager | The browser with Supabase, and back by a `questline://` link |
| Login on the device | A file of the app, encrypted with a key in the Keystore | Keychain |
| Background work | WorkManager | A timer. The app runs all the time anyway |
| Update | `androidUpdate` | The same GitHub release, with a `Questline.zip` beside the APK. It installs while nothing is open. With the window open, a line on Today asks for a tap |
| Usage, crashes | PostHog, Crashlytics | PostHog over HTTP. No Clarity and no Crashlytics for this target |

- The tables on the server and on the device don't change
- A normal window shows the whole app (`QuestlineShell`), and Settings has a group "Notch". Without a notch the group is called "This Mac" and has only "Start with the Mac". The window opens from the menu bar icon, the button in the notch, a click on a task there, or a second start of the app. The Dock icon is only there while the window is

## 6. Which technology

| Option | For | Against |
|---|---|---|
| **Compose, native (`macosArm64`)** | Proven in the trial. All components as they are, small, no Java | JetBrains doesn't list it as a supported target. We write the window ourselves |
| Compose on the JVM | The supported way for desktops | Brings Java with it, so it is bigger. How the notch window behaves there is not tried |
| SwiftUI, with our Kotlin core | The most native feel, and all of Apple's text input | Every component is built twice and drifts apart. Needs Xcode |

**Suggestion: Compose, native.** The way back is short: the screens are the same on the JVM, so only `macApp` would be written again.

## 7. Risks

| Risk | What we do |
|---|---|
| A new Compose version breaks the native Mac window | Our own window code of about 300 lines (from Compose, Apache 2.0). Compose is only raised together with the Mac tests |
| Typing takes plain keys only: no emoji window, accents, Hindi input or dictation | Not solved yet, see M7: `NSTextInputClient` in our window. If that is not enough, a native text field in the quick-add |
| Sharpness goes wrong between displays. The trial drew at half size once, because it took the scale of the other display | Read the scale again whenever the window or a display changes |
| VoiceOver can't read it, because Compose doesn't describe its screens to macOS on this target | Accepted for now, in the notch and in the window. It needs a bridge of our own to Apple's accessibility interface, or a Compose version that brings one |
| Without Apple's $99 a year, macOS blocks the downloaded app at first | `curl` in the Terminal avoids it, or "Open Anyway" in the settings. The own Mac isn't affected |
| macOS may ask for permissions again after each update | Releases are signed with a key of our own, always the same one ([decision 24](../adr/0024-mac-login-and-updates.md)) |
| The hidden space tricks of other apps break with macOS updates | Only public interfaces. So nothing on the lock screen |

## 8. Steps

Each one ends with something that can be used.

| Step | Contents | Done when |
|---|---|---|
| **M1 Base** (done) | `macosArm64` for all modules, `iosMain` becomes `appleMain`, the font, a Mac job on GitHub | The rule tests run on the Mac, and Android is unchanged |
| **M2 Notch window** (built) | `macApp`, own window, hover, shortcut, Esc, displays, full screen | It opens 50 times out of 50 on purpose, and never while working for an hour |
| **M3 The day in it** (built) | `DayList`, `NotchScreen`, ears, keyboard, hover, prompts, cheers, real database | A day can be run from the notch alone |
| **M4 The whole app** (built) | Menu bar icon, normal window, settings, start at login | Everything of the phone app can be reached |
| **M5 Same list everywhere** (built) | Login, sync, signing, updates | A task from the phone is in the notch, and the other way round |
| **M6 Around it** (built) | Calendar, notices, usage | The next meeting is in the ear, and a reminder rings |
| **M7 Real text input** (not built) | `NSTextInputClient`: accents, Hindi, the emoji window, dictation | An emoji and a Hindi word can be typed into a task |

Speed limits, the same way as for the phone panel: first frame below 100 ms, below 1% CPU while closed, below 150 MB. Nothing measures them by itself yet. Before a release, look at the last two in Activity Monitor.

**Later:** drop a link or a file on the notch to make a task, a focus timer in the ear, iOS.

## 9. Build and start it

```
./gradlew :macApp:bundleApp
open macApp/build/Questline.app
```

Its tasks are in `~/Library/Application Support/Questline`. A build without a release number uses the debug project of Supabase, see [decision 34](../adr/0034-debug-server.md).

Without a key, macOS sees a new app after each build, and asks again before it gives out the login. `tools/sign-mac.sh macApp/build/Questline.app` signs it with the key of the releases.

The log is in the Console app, under the subsystem `io.github.ezio4518.questline`. In the Terminal: `log show --predicate 'subsystem == "io.github.ezio4518.questline"'`.

## 10. Install a release

It needs a Mac with Apple silicon. On an Intel Mac the download works, but the app doesn't open.

```
curl -L https://github.com/ezio4518/questline/releases/latest/download/Questline.zip -o /tmp/Questline.zip
ditto -x -k /tmp/Questline.zip /Applications
open /Applications/Questline.app
```

Questline asks for the calendar and for notifications when you turn them on, in the first pages or in Settings. The calendar is the one of the Calendar app: a Google account has to be in System Settings → Internet Accounts, with Calendars on.

A download by the browser is blocked at first, as Apple doesn't know our key. Then "Open Anyway" in System Settings → Privacy & Security helps. After that, the app updates itself ([releases.md](../releases.md)). Where it may not write to its own folder, a line on Today leads to the download instead.

## 11. Choices of the owner

| # | Question | Chosen |
|---|---|---|
| 1 | Open: wide (2A) or tall (2B)? | 2A |
| 2 | Ears beside the closed notch: on from the start? | On, with a switch |
| 3 | Technology | Compose, native |
