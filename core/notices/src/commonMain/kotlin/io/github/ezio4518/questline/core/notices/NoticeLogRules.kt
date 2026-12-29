package io.github.ezio4518.questline.core.notices

import io.github.ezio4518.questline.core.model.Task
import io.github.ezio4518.questline.core.rules.Notice
import io.github.ezio4518.questline.core.rules.Now
import io.github.ezio4518.questline.core.rules.Planned
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** Notifications this close together make one sound. */
private val ONE_SOUND = 5.minutes

private val PANEL_AGAIN = 24.hours

/** Whether the alarm was set for [planned], which is due by now. */
internal fun NoticeLog.hasWaitedFor(planned: Planned): Boolean =
    next != null && (planned.at >= next || planned.id in waiting)

/** The user can add a meeting that starts in a few minutes, or the calendar can come too late. */
internal fun NoticeLog.isUnsaidMeeting(planned: Planned): Boolean =
    planned.notice is Notice.EventSoon && planned.id !in said

/** Without the ones whose reminder the user has changed since. */
internal fun NoticeLog.withoutOldSnoozes(tasks: List<Task>): NoticeLog {
    val times = tasks.associate { it.id to it.reminderTime }
    return copy(snoozed = snoozed.filter { (id, it) -> it.time == null || it.time == times[id] })
}

/** The snoozes that are still to come in [planned]. */
internal fun NoticeLog.snoozesIn(planned: List<Planned>, now: Instant) = planned
    .filter { it.at > now }
    .mapNotNull { (it.notice as? Notice.Reminder)?.run { task.id to it.at } }
    .toSet()
    .let { coming -> snoozed.filter { (id, snooze) -> id to snooze.until in coming } }

/**
 * Whether [notice] comes without a sound. The user counts on hearing a reminder, so only another one
 * takes its sound, and only while that is still open.
 */
internal fun NoticeLog.isQuiet(notice: Notice, now: Instant, openReminders: Set<String>): Boolean =
    when {
        notice is Notice.PanelStopped -> true
        !now.isWithin(ONE_SOUND, after = lastSound) -> false
        notice is Notice.Reminder -> soundOf in openReminders
        else -> true
    }

internal fun NoticeLog.saidThatPanelStopped(now: Instant): Boolean =
    now.isWithin(PANEL_AGAIN, after = panelSaid)

internal fun NoticeLog.sentOn(now: Now): Int = if (sentOn == now.today) sent else 0

/** False when [after] is in the future, as after the user set the clock back. */
private fun Instant.isWithin(time: Duration, after: Instant?): Boolean =
    after != null && this - after in Duration.ZERO..<time
