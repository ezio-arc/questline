package io.github.ezio4518.questline.core.notices

import io.github.ezio4518.questline.core.data.CommandResult
import io.github.ezio4518.questline.core.data.Quests
import io.github.ezio4518.questline.core.data.SettingsRepository
import io.github.ezio4518.questline.core.data.Snapshot
import io.github.ezio4518.questline.core.data.Surface
import io.github.ezio4518.questline.core.model.AppSettings
import io.github.ezio4518.questline.core.model.CalendarSnapshot
import io.github.ezio4518.questline.core.model.NoticeKind
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.rules.Command
import io.github.ezio4518.questline.core.rules.Notice
import io.github.ezio4518.questline.core.rules.Now
import io.github.ezio4518.questline.core.rules.Planned
import io.github.ezio4518.questline.core.rules.SaveDay
import io.github.ezio4518.questline.core.rules.Thresholds
import io.github.ezio4518.questline.core.rules.agenda
import io.github.ezio4518.questline.core.rules.fitInto
import io.github.ezio4518.questline.core.rules.isNudge
import io.github.ezio4518.questline.core.rules.isOpenOn
import io.github.ezio4518.questline.core.rules.takesRoom
import io.github.ezio4518.questline.core.words.words
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

private val CALENDAR_WAIT = 3.seconds

/**
 * Says what is due and sets the alarm for what comes next. Only one alarm is ever set, because
 * every change of a task can move all that comes after it. The same alarm turns the day while nobody
 * has the app open.
 */
class NoticeEngine(
    private val quests: Quests,
    private val settings: SettingsRepository,
    private val calendar: Flow<CalendarSnapshot>,
    private val store: NoticeLogStore,
    private val phone: PhoneOutlets,
    private val reports: NoticeReports
) {
    private val oneAtATime = Mutex()
    private val thresholds = Thresholds()

    /** For as long as the app runs, every change sets the alarm again. */
    fun startIn(scope: CoroutineScope) {
        scope.launch {
            val wishes = settings.settings.map {
                Triple(it.mutedNotices, it.panel.isOn, it.wording)
            }
            val state = quests.snapshots.map { it.state }
            combine(state, wishes, calendar, phone.clock.style) { state, wishes, calendar, style ->
                listOf(state, wishes, calendar, style)
            }.distinctUntilChanged().collect { tick() }
        }
    }

    /** To be called when the alarm rings, and after everything that makes the phone forget it. */
    suspend fun tick() = update { log, _ -> log }

    /** Reminds of [id] again a little later. */
    suspend fun snooze(id: TaskId) = update { log, (state, now) ->
        val time = state.tasks.find { it.id == id }?.reminderTime
        log.copy(snoozed = log.snoozed + (id to Snooze(now.instant + thresholds.snooze, time)))
    }

    /** Does what the user chose on the reminder of [id], as far as that needs no screen. */
    suspend fun answer(action: NoticeAction, id: TaskId) {
        when (action) {
            NoticeAction.DONE -> quests.send(Command.Complete(id), Surface.NOTIFICATION)
            NoticeAction.SNOOZE -> snooze(id)
            // The task can be a Main Quest by now. Nobody can be asked here, and the button was
            // clear enough.
            NoticeAction.PUSH ->
                quests.send(Command.Push(id, confirmed = true), Surface.NOTIFICATION)

            NoticeAction.PUSH_IN_APP, NoticeAction.OPEN -> Unit
        }
        tick()
    }

    /**
     * Only the user can bring the panel back.
     *
     * @param isOverAgain we had stopped it, and not the phone.
     */
    suspend fun panelStopped(isOverAgain: Boolean = false) = oneAtATime.withLock {
        val settings = settings.settings.first()
        val now = quests.snapshots.first().now
        val log = store.read()
        val isNews = !log.saidThatPanelStopped(now.instant) && !phone.app.isSeen()
        if (isNews && settings.wantsPanelNotice && !now.isNight(settings.rules)) {
            val notice = Notice.PanelStopped(isOverAgain)
            val said = say(listOf(notice), log, now, settings)
            // The phone looks again every few minutes, and one line a day is enough for the count.
            reports.said(said.sent, said.capped.takeUnless { now.panelId in log.said }.orEmpty())
            store.write(
                if (said.capped.isEmpty()) {
                    said.log.copy(panelSaid = now.instant.takeIf { said.sent.isNotEmpty() })
                } else {
                    said.log.copy(said = log.said + now.panelId)
                }
            )
        }
    }

    /** What [panelStopped] said is no longer true. */
    fun panelIsBack() = phone.notifier.hide(Notice.PanelStopped())

    private suspend fun update(change: (NoticeLog, Snapshot) -> NoticeLog) = oneAtATime.withLock {
        val opened = openedDay()
        val (state, now) = opened
        val settings = settings.settings.first()
        val calendar = readCalendar()
        val log = change(store.read(), opened).withoutOldSnoozes(state.tasks)
        val snoozed = log.snoozed.mapValues { it.value.until }
        val all = agenda(state, now, snoozed, thresholds, calendar)
        val (past, coming) = all.filter { it.notice.kind !in settings.mutedNotices }
            .partition { it.at <= now.instant }
        val open = past.filter { now.instant < it.until }

        // Until the calendar is there, nobody knows that a meeting is off.
        val unknown = if (calendar == CalendarSnapshot.Reading) log.said else emptySet()
        phone.notifier.keep(
            open.keys + unknown + setOfNotNull(PANEL.takeIf { settings.wantsPanelNotice })
        )
        val said = sayNew(open, log, now, settings)

        val ends = open.map { it.until }
        val next = (coming.map { it.at } + ends + now.nextDayStart).min()
        store.write(
            said.copy(
                next = next,
                waiting = coming.map { it.id }.toSet(),
                said = said.said intersect (open.keys + unknown + now.panelId),
                snoozed = log.snoozesIn(all, now.instant)
            )
        )
        phone.alarm.wakeAt(next)
    }

    /** Says what is new in [open], and brings the rest up to date. */
    private suspend fun sayNew(
        open: List<Planned>,
        log: NoticeLog,
        now: Now,
        settings: AppSettings
    ): NoticeLog {
        val (new, old) = open.partition { log.hasWaitedFor(it) || log.isUnsaidMeeting(it) }
        for (planned in old) {
            phone.notifier.refresh(settings.card(planned.notice, phone))
        }
        val late = new.filter(log::hasWaitedFor)
        if (late.isNotEmpty()) reports.due(late.size, late = now.instant - late.first().at)
        val due = new.map { it.notice }.filterNot { it.isNudge && phone.app.isSeen() }
        val reminders = open.filter { it.notice is Notice.Reminder }
        val said = say(due, log, now, settings, reminders.keys)
        reports.said(said.sent, said.capped)
        val meetings = said.sent.filterIsInstance<Notice.EventSoon>().map { it.key }
        return said.log.copy(said = log.said + meetings)
    }

    /** A process that the alarm just started has not read it yet. No reminder waits long for it. */
    private suspend fun readCalendar(): CalendarSnapshot = withTimeoutOrNull(CALENDAR_WAIT) {
        calendar.first { it != CalendarSnapshot.Reading }
    } ?: CalendarSnapshot.Reading

    /**
     * The first tick after the day boundary moves on what yesterday left behind. When the user was
     * not here yesterday, that waits for them, and every tick asks again.
     */
    private suspend fun openedDay(): Snapshot {
        val before = quests.snapshots.first()
        if (before.state.day.isOpenOn(before.now.today)) return before

        val result = quests.send(Command.StartDay, Surface.NOTIFICATION)
        val after = quests.snapshots.first()
        if (result is CommandResult.Saved && result.decision.effects.any { it is SaveDay }) {
            reports.dayOpened(late = after.now.instant - after.now.dayStart)
        }
        return after
    }

    /**
     * Says as much of [due] as the day has room for.
     *
     * @param openReminders their keys.
     */
    private fun say(
        due: List<Notice>,
        log: NoticeLog,
        now: Now,
        settings: AppSettings,
        openReminders: Set<String> = emptySet()
    ): Said {
        val (allowed, capped) = due.fitInto(room = thresholds.noticesPerDay - log.sentOn(now))
        var after = log
        val sent = allowed.sortedByDescending { it is Notice.Reminder }.filter { notice ->
            val isSilent = after.isQuiet(notice, now.instant, openReminders)
            val isShown = phone.notifier.show(settings.card(notice, phone), isSilent)
            if (isShown && !isSilent) {
                after = after.copy(lastSound = now.instant, soundOf = notice.key)
            }
            isShown
        }
        val count = log.sentOn(now) + sent.count { it.takesRoom }
        return Said(after.copy(sentOn = now.today, sent = count), sent, capped)
    }
}

/** @property log the one after that. */
private class Said(val log: NoticeLog, val sent: List<Notice>, val capped: List<Notice>)

private val PANEL = Notice.PanelStopped().key

private val List<Planned>.keys: Set<String> get() = map { it.notice.key }.toSet()

private val Now.panelId: String get() = "$PANEL $today"

private fun AppSettings.card(notice: Notice, phone: PhoneOutlets) =
    wording.words.card(notice, phone.clock.style.value)

/** Who turned the panel off has nothing to fix. */
private val AppSettings.wantsPanelNotice: Boolean
    get() = panel.isOn && NoticeKind.PANEL_STOPPED !in mutedNotices
