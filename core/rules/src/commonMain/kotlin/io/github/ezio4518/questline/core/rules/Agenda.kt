package io.github.ezio4518.questline.core.rules

import io.github.ezio4518.questline.core.model.CalendarProblem
import io.github.ezio4518.questline.core.model.CalendarSnapshot
import io.github.ezio4518.questline.core.model.Ritual
import io.github.ezio4518.questline.core.model.Task
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.model.TaskStatus
import io.github.ezio4518.questline.core.model.Tier
import io.github.ezio4518.questline.core.model.problem
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil

/**
 * All that the app has to say about [state] and [calendar], also what was due earlier today. A
 * snoozed task has the time in [snoozed] in place of its own.
 */
fun agenda(
    state: State,
    now: Now,
    snoozed: Map<TaskId, Instant> = emptyMap(),
    thresholds: Thresholds = Thresholds(),
    calendar: CalendarSnapshot = CalendarSnapshot.Off
): List<Planned> {
    val reminders = reminders(state, now, snoozed, thresholds)
    val nudges = nudges(state, now, thresholds, calendar)
    val headsUps = calendar.headsUps(state.settings, now, thresholds)
    return (reminders + nudges + headsUps).sortedBy { it.at }
}

private fun reminders(
    state: State,
    now: Now,
    snoozed: Map<TaskId, Instant>,
    thresholds: Thresholds
): List<Planned> = state.tasks.filter { it.status == TaskStatus.Open }.mapNotNull { task ->
    val date = task.dayToRemind(now) ?: return@mapNotNull null
    val time = task.reminderTime ?: return@mapNotNull null
    // A task that went to another day is reminded of there, at its own time.
    val later = snoozed[task.id]?.takeIf { date <= now.today }
    // The reminder of a day that is over would come much too late, as after days with no power.
    val own = now.instantAt(date, time).takeIf { date >= now.today }
    (later ?: own)?.let { at ->
        val isLate = later != null || now.instant - at > thresholds.reminderIsNowFor
        val notice = Notice.Reminder(task, task.pushAsks(state, thresholds), isLate)
        Planned(at, notice, id = "${notice.key} ${later ?: "$date $time"}")
    }
}

/** A repeating task stays on an old day while the user is away, but its next time comes anyway. */
private fun Task.dayToRemind(now: Now): LocalDate? = plannedDate?.let { date ->
    val repeatsToday = repeatRule?.onOrAfter(now.today) == now.today
    if (date < now.today && repeatsToday) now.today else date
}

/** Only for today, because the next day brings its own. They stop when the user stays away. */
private fun nudges(
    state: State,
    now: Now,
    thresholds: Thresholds,
    calendar: CalendarSnapshot
): List<Planned> {
    val today = now.today
    val daysAway = state.day.lastActiveDate?.daysUntil(today)
    if (daysAway == null || daysAway > thresholds.nudgesStopAfterDays) return emptyList()

    val open = state.tasks.unfinishedToday(today)
    val done = state.tasks.doneToday(now).size
    val bosses = open.filter { it.needsDecision }.map { it.title }
    val wake = now.instantAt(today, state.settings.wake)
    val sleep = now.bedtime(state.settings)
    val morningEnds = wake + thresholds.lockInFor
    fun nudge(at: Instant, notice: Notice, until: Instant) =
        Planned(at, notice, until, id = "${notice.key} $today")
    return buildList {
        if (bosses.isNotEmpty()) add(nudge(wake, Notice.FinalBoss(bosses), morningEnds))
        if (calendar.problem == CalendarProblem.NOT_ALLOWED) {
            add(nudge(wake, Notice.CalendarBroken, until = sleep))
        }
        if (open.isNotEmpty() && !state.day.isFinished(Ritual.LOCK_IN, today)) {
            val lockIn = Notice.LockIn(
                main = open.count { it.tier == Tier.MAIN },
                meetings = calendar.meetingsToday(now)
            )
            add(nudge(wake + thresholds.lockInNudgeAfter, lockIn, morningEnds))
        }
        if (open.size + done > 0 && !state.day.isFinished(Ritual.WRAP_UP, today)) {
            val wrapUp = Notice.WrapUp(done, open.size)
            add(nudge(sleep - thresholds.wrapUpNudgeBefore, wrapUp, sleep))
        }
    }
}
