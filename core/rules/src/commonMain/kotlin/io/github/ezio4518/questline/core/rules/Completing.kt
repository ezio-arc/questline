package io.github.ezio4518.questline.core.rules

import io.github.ezio4518.questline.core.model.Outcome
import io.github.ezio4518.questline.core.model.Task
import io.github.ezio4518.questline.core.model.TaskStatus
import io.github.ezio4518.questline.core.model.Tier
import kotlinx.datetime.LocalDate

/** The outcome table of the product spec, section 5. */
fun outcome(dueDate: LocalDate?, today: LocalDate): Outcome = when {
    dueDate == null || today == dueDate -> Outcome.ON_TIME
    today < dueDate -> Outcome.EARLY
    else -> Outcome.LATE
}

/** Closes [task] as done, and leaves its next repeat. Only the outcome goes by [doneOn]. */
internal fun finish(
    task: Task,
    state: State,
    context: RuleContext,
    doneOn: LocalDate = context.now.today
): List<Effect> {
    val outcome = outcome(task.dueDate, doneOn)
    val done = SaveTask(task.closed(TaskStatus.Done(context.now.instant, outcome)))
    val repeated = nextRepeat(task, state, context)?.let {
        listOf(SaveTask(it)) + state.freshChecklist(task.id, it.id) { item ->
            state.nextRound(item.id, context)
        }
    }.orEmpty()
    return listOf(done) + repeated
}

internal fun complete(task: Task, state: State, context: RuleContext): List<Effect> {
    val today = context.now.today
    val outcome = outcome(task.dueDate, today)
    val changes = finish(task, state, context)

    val after = state.after(changes)
    val score = after.dayRecord(today, context.now)
    val isOfToday = task.plannedDate?.let { it <= today } ?: false
    val sweeps = task.tier == Tier.MAIN && isOfToday && score.isCleanSweep
    val celebrateSweep = if (sweeps && state.day.lastSweepDate != today) {
        listOf(SaveDay(state.day.copy(lastSweepDate = today)), CelebrateCleanSweep(score.mainTotal))
    } else {
        emptyList()
    }
    val doneToday = after.tasks.doneToday(context.now).size
    return changes + CelebrateDone(task.id, outcome, doneToday) + celebrateSweep
}

/** The day after this one on which the task repeats, or null when it doesn't. */
internal fun Task.dayOfNext(today: LocalDate): LocalDate? =
    repeatRule?.after(maxOf(today, plannedDate ?: today))

/** A finished repeating task leaves a fresh one on its next day. */
private fun nextRepeat(task: Task, state: State, context: RuleContext): Task? {
    val date = task.dayOfNext(context.now.today) ?: return null
    val next = task.copy(
        id = state.nextRound(task.id, context),
        createdAt = context.now.instant,
        dueDate = null,
        untouchedDays = 0,
        repeatOf = task.id
    )
    return listOf(next).placedAtBottom(date, state).single()
}
