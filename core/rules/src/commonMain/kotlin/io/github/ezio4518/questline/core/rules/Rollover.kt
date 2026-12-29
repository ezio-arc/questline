package io.github.ezio4518.questline.core.rules

import io.github.ezio4518.questline.core.model.DayState
import io.github.ezio4518.questline.core.model.Task
import io.github.ezio4518.questline.core.model.TaskStatus
import io.github.ezio4518.questline.core.model.Tier
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus

/**
 * Closes the days before today and brings their unfinished tasks along. The alarm at the day
 * boundary and every opening of the app call this. Only the first call of a day closes days. A
 * later one brings along what a sync added to the days before.
 *
 * The alarm waits when the user was away for the whole last day. Otherwise a week away would push
 * every task seven times. The gap is settled in one go when the user is back, with one push for
 * each task, and after two missed days the user sees Catch-up.
 */
internal fun openDay(userIsHere: Boolean, state: State, context: RuleContext): List<Effect> {
    val today = context.now.today
    val day = if (userIsHere) state.day.seenOn(today) else state.day
    val missedDays = state.day.lastActiveDate?.takeUnless { it.isFromWrongClock(today) }
        ?.let { it.daysUntil(today) - 1 }
    val left = state.tasks.filter { it.isLeftFromBefore(today) }.sortedWith(LIST_ORDER)
    val rolled = if (state.settings.autoRollover) rollOver(left, state, context) else emptyList()

    return when {
        state.day.isOpenOn(today) -> if (day == state.day) rolled else rolled + SaveDay(day)
        !userIsHere && (missedDays == null || missedDays > 0) -> emptyList()
        else -> {
            closeDays(state, context.now) +
                rolled +
                broughtBack(state.after(rolled), today) +
                SaveDay(day.copy(lastRolloverDate = today)) +
                catchUp(left, missedDays, context.thresholds)
        }
    }
}

/** Whether the rollover to [today] is done. After a flight west, the open day can be tomorrow. */
fun DayState.isOpenOn(today: LocalDate): Boolean =
    lastRolloverDate?.let { it >= today && !it.isFromWrongClock(today) } ?: false

internal fun DayState.seenOn(today: LocalDate): DayState {
    val isSeen = lastActiveDate?.let { it >= today && !it.isFromWrongClock(today) } ?: false
    return if (isSeen) this else copy(lastActiveDate = today)
}

/** No flight puts a day further ahead than tomorrow. */
private fun LocalDate.isFromWrongClock(today: LocalDate): Boolean =
    this > today.plus(1, DateTimeUnit.DAY)

/** The rollover of a day that a wrong clock opened took all open tasks along to it. */
private fun broughtBack(state: State, today: LocalDate): List<Effect> {
    val wrongDay = state.day.lastRolloverDate?.takeIf { it.isFromWrongClock(today) }
    if (wrongDay == null || !state.settings.autoRollover) return emptyList()
    return state.tasks.filter { it.status == TaskStatus.Open && it.plannedDate == wrongDay }
        .sortedWith(LIST_ORDER).placedAtBottom(today, state).map(::SaveTask)
}

/** Main Quest first, then the oldest day, then the user's own order. */
private val LIST_ORDER = compareBy<Task>({ it.tier }, { it.plannedDate }).then(BY_RANK)

private fun rollOver(left: List<Task>, state: State, context: RuleContext): List<Effect> {
    val today = context.now.today
    val (climbing, quiet) = left.partition { it.canClimb }
    val (toVault, staying) = quiet.partition { it.goesBackToVault(context.thresholds) }

    val (counted, notYet) = climbing.partition { it.wasPushedInThisGap(state.day, today) }
    val climbed = notYet.map { it.climbed(state, context.thresholds) }
    val onTop = (counted + climbed).sortedBy { task -> climbing.indexOfFirst { it.id == task.id } }
        .map { it.leftOnceMore() }.placedOnTop(today, state).map(::SaveTask)
    val stayed = staying.map { it.leftOnceMore() }
        .placedAtBottom(today, state.after(onTop)).map(::SaveTask)
    return onTop +
        stayed +
        toVault.placedInVault(state.after(onTop + stayed)).map(::SaveTask) +
        notYet.filterNot { it.needsDecision }.mapNotNull { task ->
            task.plannedDate?.let { AddPush(pushEvent(task, it, today, auto = true, context)) }
        } +
        climbed.filter { it.needsDecision }.map { AskFinalBoss(it.id) }
}

private fun Task.leftOnceMore(): Task = copy(untouchedDays = untouchedDays + 1)

/** The alarm still ran on the first day without the user, and already pushed this task then. */
private fun Task.wasPushedInThisGap(day: DayState, today: LocalDate): Boolean {
    val opened = day.lastRolloverDate
    val lastSeen = day.lastActiveDate
    if (opened == null || lastSeen == null) return false
    return untouchedDays > 0 && plannedDate == opened && lastSeen < opened && opened < today
}

/**
 * This rollover ends one more untouched day. A repeating task stays, because its next one only
 * comes when this one is finished.
 */
private fun Task.goesBackToVault(thresholds: Thresholds): Boolean = tier == Tier.BONUS &&
    repeatRule == null &&
    untouchedDays + 1 >= thresholds.bonusToVaultAfterDays

private fun catchUp(left: List<Task>, missedDays: Int?, thresholds: Thresholds): List<Effect> {
    val wasAway = missedDays == null || missedDays >= thresholds.catchUpAfterMissedDays
    if (!wasAway || left.isEmpty()) return emptyList()
    val byDay = left.mapNotNull { task -> task.plannedDate?.let { it to task.id } }
        .sortedBy { (date, _) -> date }
        .groupBy({ (date, _) -> date }, { (_, id) -> id })
    return listOf(ShowCatchUp(byDay, missedDays))
}
