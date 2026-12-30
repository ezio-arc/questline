package io.github.ezio4518.questline.core.rules

import io.github.ezio4518.questline.core.model.ChecklistItemId
import io.github.ezio4518.questline.core.model.Task
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.model.TaskStatus

private const val OF_DAY = '@'

internal fun sendToVault(
    tasks: List<Task>,
    which: Occurrences?,
    state: State,
    context: RuleContext
): List<Effect> {
    val repeating = tasks.filter { it.repeatRule != null }
    return when {
        which == null && repeating.isNotEmpty() -> listOf(AskWhichOnes(repeating.ids))
        which == Occurrences.ONLY_THIS -> sendOneToVault(tasks, repeating, state, context)
        else -> tasks.map { it.copy(repeatRule = null) }.placedInVault(state).map(::SaveTask)
    }
}

private fun sendOneToVault(
    tasks: List<Task>,
    repeating: List<Task>,
    state: State,
    context: RuleContext
): List<Effect> {
    val copies = repeating.associate { it.id to state.idForVault(it, context) }
    val waiting = tasks.map { task ->
        copies[task.id]?.let { task.copy(id = it, repeatRule = null, repeatOf = null) } ?: task
    }
    val inVault = waiting.placedInVault(state).map(::SaveTask) +
        copies.flatMap { (from, to) -> state.checklistForVault(from, to) }
    return repeating.fold<Task, List<Effect>>(inVault) { effects, task ->
        effects + skip(task, state.after(effects), context)
    }
}

internal fun letGo(
    task: Task,
    which: Occurrences?,
    state: State,
    context: RuleContext
): List<Effect> = when {
    task.repeatRule == null || which == Occurrences.ALL ->
        listOf(SaveTask(task.closed(TaskStatus.Dropped(context.now.instant))))

    which == null -> listOf(AskWhichOnes(listOf(task.id)))
    else -> skip(task, state, context)
}

/** A finished one is in the list too, and its next one is there already. */
internal fun delete(
    task: Task,
    which: Occurrences?,
    state: State,
    context: RuleContext
): List<Effect> {
    val series = state.openRepeatsFrom(task)
    return when {
        series.isEmpty() -> state.deleted(task.id)
        which == null -> listOf(AskWhichOnes(listOf(task.id)))
        which == Occurrences.ALL ->
            (series.ids + task.id).distinct().fold(emptyList()) { effects, id ->
                effects + state.after(effects).deleted(id)
            }

        task.status == TaskStatus.Open -> skip(task, state, context)
        else -> state.deleted(task.id)
    }
}

/**
 * The task itself moves on to its next day. With a new task instead, a device that finishes this one
 * at the same time would make a second one.
 */
private fun skip(task: Task, state: State, context: RuleContext): List<Effect> {
    val date = task.dayOfNext(context.now.today) ?: return emptyList()
    val next = listOf(task.withoutCount().copy(dueDate = null)).placedAtBottom(date, state).single()
    return listOf(SaveTask(next)) +
        state.checklist.of(task.id).filter { it.done }.map { SaveItem(it.copy(done = false)) }
}

private fun State.openRepeatsFrom(task: Task): List<Task> {
    val isOpen = task.status == TaskStatus.Open && task.repeatRule != null
    return tasks.filter { it.repeatOf == task.id }.flatMap(::openRepeatsFrom) +
        listOf(task).filter { isOpen }
}

/** Two devices that both send the one of this day to the Vault offline make one task of it. */
private fun State.idForVault(task: Task, context: RuleContext): TaskId =
    TaskId("${task.id.value}$OF_DAY${task.plannedDate ?: context.now.today}")
        // The server takes no long ids, so a copy of a copy gets a fresh one.
        .takeIf { OF_DAY !in task.id.value && find(it) == null }
        ?: TaskId(context.newId())

/** What is ticked already stays ticked. */
private fun State.checklistForVault(from: TaskId, to: TaskId): List<Effect> =
    checklist.of(from).mapIndexed { index, item ->
        SaveItem(item.copy(id = ChecklistItemId("${to.value}#$index"), taskId = to))
    }

private val List<Task>.ids: List<TaskId> get() = map { it.id }
