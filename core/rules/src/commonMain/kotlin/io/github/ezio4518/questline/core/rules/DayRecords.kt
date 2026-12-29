package io.github.ezio4518.questline.core.rules

import io.github.ezio4518.questline.core.model.DayRecord
import io.github.ezio4518.questline.core.model.Task
import io.github.ezio4518.questline.core.model.TaskStatus
import io.github.ezio4518.questline.core.model.Tier
import kotlinx.datetime.LocalDate

/** The record of each day that is over and not closed yet. */
internal fun closeDays(state: State, now: Now): List<Effect> {
    val firstOpenDay = state.day.lastRolloverDate ?: return emptyList()
    return state.tasks.mapNotNull { it.plannedDate }
        .filter { it >= firstOpenDay && it < now.today }
        .distinct().sorted()
        .map { state.dayRecord(it, now) }
        .filter { it.mainTotal > 0 }
        .map(::CloseDay)
}

/**
 * How the Main Quest of [date] stands now. What an earlier day left open counts too, because the
 * user sees it on [date]. A task that was let go doesn't count. Neither does one that was done on
 * an earlier day, or [date] could start as a Clean sweep.
 */
fun State.dayRecord(date: LocalDate, now: Now): DayRecord {
    val main = tasks.filter { it.tier == Tier.MAIN && countsOn(date, it, now) }
    return DayRecord(date, main.size, main.count { it.status is TaskStatus.Done })
}

private fun State.countsOn(date: LocalDate, task: Task, now: Now): Boolean = when {
    task.isLeftFromBefore(date) -> true
    task.plannedDate != date || task.status is TaskStatus.Dropped -> false
    // After a flight the time of a completion can read as the day before, but a sweep is a sweep.
    else -> day.lastSweepDate == date || !task.wasDoneBefore(date, now)
}

private fun Task.wasDoneBefore(date: LocalDate, now: Now): Boolean {
    val done = status as? TaskStatus.Done ?: return false
    return now.copy(instant = done.at).today < date
}
