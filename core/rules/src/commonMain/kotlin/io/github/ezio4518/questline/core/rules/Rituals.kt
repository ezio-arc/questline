package io.github.ezio4518.questline.core.rules

import io.github.ezio4518.questline.core.model.DayState
import io.github.ezio4518.questline.core.model.Ritual
import io.github.ezio4518.questline.core.model.Task
import io.github.ezio4518.questline.core.model.TaskStatus
import io.github.ezio4518.questline.core.model.Tier
import kotlinx.datetime.LocalDate

/** The ritual that fits the time of day, unless it was done or there is nothing to look at. */
fun ritualFor(state: State, now: Now, thresholds: Thresholds = Thresholds()): Ritual? {
    val today = now.today
    val open = state.tasks.unfinishedToday(today)
    val evening = now.bedtime(state.settings) - thresholds.wrapUpBefore
    val noon = now.instantAt(today, state.settings.wake) + thresholds.lockInFor
    return when {
        now.instant >= evening -> Ritual.WRAP_UP.takeIf {
            !state.day.isFinished(Ritual.WRAP_UP, today) &&
                (open.isNotEmpty() || state.tasks.doneToday(now).isNotEmpty())
        }

        now.instant < noon ->
            Ritual.LOCK_IN.takeIf {
                !state.day.isFinished(Ritual.LOCK_IN, today) && open.isNotEmpty()
            }

        else -> null
    }
}

/**
 * What an earlier day left to today by itself, Main Quest first. What the user moved here is
 * decided already. A task in Final Boss is not in it, because that has its own question. Neither is
 * Bonus, which moves along without a word.
 */
fun List<Task>.carriedOver(today: LocalDate): List<Task> = unfinishedToday(today).filter {
    !it.needsDecision && (it.isLeftFromBefore(today) || it.untouchedDays > 0)
}

/** The open tasks of today that somebody has to decide on in the evening. */
fun List<Task>.unfinishedToday(today: LocalDate): List<Task> =
    openToday(Tier.MAIN, today) + openToday(Tier.SIDE, today)

/** The latest one first. */
fun List<Task>.doneToday(now: Now): List<Task> = this
    .mapNotNull { task -> (task.status as? TaskStatus.Done)?.let { task to it.at } }
    .filter { (_, at) -> now.copy(instant = at).today == now.today }
    .sortedByDescending { (_, at) -> at }
    .map { (task, _) -> task }

fun DayState.isFinished(ritual: Ritual, today: LocalDate): Boolean = today == when (ritual) {
    Ritual.LOCK_IN -> lastLockInDate
    Ritual.WRAP_UP -> lastWrapUpDate
}

/** A second tap changes nothing. */
internal fun finishRitual(ritual: Ritual, day: DayState, today: LocalDate): List<Effect> =
    if (day.isFinished(ritual, today)) emptyList() else listOf(SaveDay(day.finished(ritual, today)))

private fun DayState.finished(ritual: Ritual, today: LocalDate): DayState = when (ritual) {
    Ritual.LOCK_IN -> copy(lastLockInDate = today)
    Ritual.WRAP_UP -> copy(lastWrapUpDate = today)
}
