package io.github.ezio4518.questline.core.rules

import io.github.ezio4518.questline.core.model.ChecklistItemId
import io.github.ezio4518.questline.core.model.Task
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.model.TaskStatus
import io.github.ezio4518.questline.core.model.Tier
import kotlinx.datetime.LocalDate

/**
 * Takes back a completion, and the next repeat that came with it. When the user closed or changed
 * that one already, the series has moved on, so this task comes back as a single one.
 */
internal fun reopen(task: Task, state: State, context: RuleContext): List<Effect> {
    if (task.status !is TaskStatus.Done) return emptyList()
    val today = context.now.today
    val (unused, used) = state.tasks.filter { it.repeatOf == task.id }
        .partition { state.isUntouchedCopy(it, task) }
    val open = task.copy(
        status = TaskStatus.Open,
        repeatRule = task.repeatRule.takeIf { used.isEmpty() }
    )
    val planned = task.plannedDate
    val back = if (planned != null && planned < today) {
        listOf(open).placedAtBottom(today, state).single()
    } else {
        open
    }
    return listOf(SaveTask(back)) + unused.flatMap { state.deleted(it.id) }
}

private fun State.isUntouchedCopy(next: Task, task: Task): Boolean {
    val steps = checklist.of(next.id)
    return next.status == TaskStatus.Open &&
        next.tier == task.tier &&
        next.details == task.details.copy(dueDate = null) &&
        steps.none { it.done } &&
        steps.map { it.title } == checklist.of(task.id).map { it.title }
}

/** Picking a day is a decision and not a dodge, so the count starts again. */
internal fun pickDate(
    task: Task,
    date: LocalDate,
    state: State,
    context: RuleContext
): List<Effect> {
    if (date < context.now.today) return listOf(Refuse(Refusal.DATE_IN_PAST))
    return listOf(task.withoutCount()).placedAtBottom(date, state).map(::SaveTask)
}

/** It keeps its count, so the next push asks again. */
internal fun doItToday(task: Task, state: State, context: RuleContext): List<Effect> {
    if (!task.needsDecision) return emptyList()
    return listOf(task.copy(tier = Tier.MAIN, needsDecision = false, untouchedDays = 0))
        .placedOnTop(context.now.today, state).map(::SaveTask)
}

/**
 * Bonus freezes the count of a task that is dragged into it. Dragged out again, the task starts a
 * fresh one.
 */
internal fun move(task: Task, tier: Tier, below: TaskId?, state: State): List<Effect> {
    if (task.needsDecision) return listOf(AskFinalBoss(task.id))
    // The row above can be from an earlier day, and ranks of two days say nothing about each other.
    val above = below?.let { state.find(it) }?.takeIf { it.plannedDate == task.plannedDate }
    val under = state.tasks
        .filter { it.isInList(task.plannedDate, tier) && it.id != task.id }
        .filter { above == null || BY_RANK.compare(it, above) > 0 }
        .sortedWith(BY_RANK)
    // Nothing fits between two equal ranks, so those that share the one above move down too.
    val twins = under.takeWhile { it.rank == above?.rank }
    val next = under.getOrNull(twins.size)?.rank
    val rank = rankBetween(above?.rank, next)
    var last = rank
    val movedDown = twins.filter { it.status == TaskStatus.Open }.map {
        last = rankBetween(last, next)
        SaveTask(it.copy(rank = last))
    }
    val leavesBonus = task.tier == Tier.BONUS && tier != Tier.BONUS
    return listOf(
        SaveTask(
            task.copy(
                tier = tier,
                rank = rank,
                pushCount = if (leavesBonus) 0 else task.pushCount,
                overdue = task.overdue && tier == Tier.MAIN,
                untouchedDays = 0
            )
        )
    ) + movedDown
}

internal fun edit(task: Task, typed: TaskDetails): List<Effect> {
    val details = typed.readable()
    details.problem()?.let { return listOf(Refuse(it)) }
    val edited = task.with(details).copy(untouchedDays = 0)
    return when {
        details.repeatRule == null -> listOf(SaveTask(edited))
        // A repeating task has no count, so a repeat would be a way around the question.
        task.needsDecision ->
            listOf(SaveTask(edited.copy(repeatRule = null)), AskFinalBoss(task.id))

        else -> listOf(SaveTask(edited.withoutCount()))
    }
}

internal fun add(new: NewTask, state: State, context: RuleContext): List<Effect> {
    val date = new.plannedDate
    val details = new.details.readable()
    val refusal = details.problem()
        ?: Refusal.DATE_IN_PAST.takeIf { date != null && date < context.now.today }
    if (refusal != null) return listOf(Refuse(refusal))

    val rank = rankBetween(state.ranks(date, new.tier, except = emptyList()).maxOrNull(), null)
    val task = Task(
        id = new.id ?: TaskId(context.newId()),
        title = details.title,
        tier = new.tier,
        rank = rank,
        createdAt = context.now.instant,
        plannedDate = date,
        linkedEventId = new.linkedEventId
    )
    return listOf(SaveTask(task.with(details)))
}

/** A copy is a new task: open, with no count, and not on a day that is over. */
internal fun duplicate(task: Task, state: State, context: RuleContext): List<Effect> {
    val date = task.plannedDate?.let { maxOf(it, context.now.today) }
    val added = add(NewTask(task.details, date, task.tier, task.linkedEventId), state, context)
    return added + added.filterIsInstance<SaveTask>()
        .flatMap { copy ->
            state.freshChecklist(task.id, copy.task.id) { ChecklistItemId(context.newId()) }
        }
}

private fun Task.with(details: TaskDetails): Task = copy(
    title = details.title,
    notes = details.notes,
    dueDate = details.dueDate,
    reminderTime = details.reminderTime,
    estimateMin = details.estimateMin,
    repeatRule = details.repeatRule,
    area = details.area
)
