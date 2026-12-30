package io.github.ezio4518.questline.core.rules

import io.github.ezio4518.questline.core.model.ChecklistItem
import io.github.ezio4518.questline.core.model.Task
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.model.TaskStatus
import kotlinx.datetime.LocalDate

/**
 * The one door for every change. It reads the state and the command and answers with effects. It
 * saves nothing and shows nothing itself, so the same input always gives the same answer.
 */
fun decide(state: State, command: Command, context: RuleContext): List<Effect> = when (command) {
    Command.StartDay -> openDay(userIsHere = false, state, context)
    Command.OpenApp -> openDay(userIsHere = true, state, context)
    is Command.FinishedOutside ->
        state.openTask(command.id)?.let { task ->
            finish(task, state, context, doneOn = context.now.dayOf(command.at))
        }.orEmpty()

    is Command.ByUser -> {
        val seen = userIsHere(state, context.now.today)
        seen + decideFor(command, state.after(seen), context)
    }
}

/**
 * A tap on a notification counts as being here too. Before today is opened it doesn't, because the
 * rollover still needs to know how long the user was away.
 */
private fun userIsHere(state: State, today: LocalDate): List<Effect> {
    val day = state.day.seenOn(today)
    return if (state.day.isOpenOn(today) && day != state.day) listOf(SaveDay(day)) else emptyList()
}

private fun decideFor(command: Command.ByUser, state: State, context: RuleContext): List<Effect> =
    when (command) {
        is Command.Add -> add(command.task, state, context)
        is Command.MoveAllToToday ->
            state.openTasks(command.ids).filter { it.isLeftFromBefore(context.now.today) }
                .placedAtBottom(context.now.today, state).map(::SaveTask)

        is Command.SendAllToVault ->
            sendToVault(state.openTasks(command.ids), command.which, state, context)

        is Command.FinishRitual -> finishRitual(command.ritual, state.day, context.now.today)

        is Command.OnOpenTask ->
            state.openTask(command.id)?.let { decideFor(it, command, state, context) }.orEmpty()

        is Command.OnItem -> decideForItem(command, state)
        is Command.Reopen -> state.find(command.id)?.let { reopen(it, state, context) }.orEmpty()
        is Command.Duplicate ->
            state.find(command.id)?.let { duplicate(it, state, context) }.orEmpty()

        is Command.Delete ->
            state.find(command.id)?.let { delete(it, command.which, state, context) }.orEmpty()
    }

private fun decideFor(
    task: Task,
    command: Command.OnOpenTask,
    state: State,
    context: RuleContext
): List<Effect> = when (command) {
    is Command.Complete -> complete(task, state, context)
    is Command.Push -> push(task, command.confirmed, state, context, command.toMain)
    is Command.PickDate -> pickDate(task, command.date, state, context)
    is Command.SendToVault -> sendToVault(listOf(task), command.which, state, context)
    is Command.DoItToday -> doItToday(task, state, context)
    is Command.LetGo -> letGo(task, command.which, state, context)
    is Command.Move -> move(task, command.tier, command.below, state)
    is Command.Edit -> edit(task, command.change(task.details))
    is Command.AddItem -> addItem(task, command.title, state, context)
}

/**
 * The effects that take [effects] back. [before] is the state they were decided on, so this only
 * fits right after the decision, as the 5 second Undo is.
 */
fun undo(before: State, effects: List<Effect>): List<Effect.Change> =
    effects.filterIsInstance<Effect.Change>().mapNotNull { change ->
        when (change) {
            is SaveTask -> change.task.id.let { before.find(it)?.let(::SaveTask) ?: DeleteTask(it) }
            is DeleteTask -> before.find(change.id)?.let(::SaveTask)
            is AddPush -> RemovePush(change.push.id)
            is RemovePush -> before.pushes.find { it.id == change.id }?.let(::AddPush)
            is SaveItem -> change.item.id.let { id ->
                before.checklist.find { it.id == id }?.let(::SaveItem) ?: DeleteItem(id)
            }

            is DeleteItem -> before.checklist.find { it.id == change.id }?.let(::SaveItem)
            is SaveDay -> SaveDay(before.day)
            // A closed day stays closed. Closing it again gives the same record.
            is CloseDay -> null
        }
    }

/**
 * Whether [undo] of [effects] still fits after [later], which led to the state [now]. It doesn't
 * when it would put back something that changed since, delete a task that got a new step, or bring
 * back a step for which there is no task or no room any more.
 *
 * @param before the state that [effects] were decided on.
 */
fun undoStillFits(before: State, effects: List<Effect>, later: List<Effect>, now: State): Boolean {
    val undone = undo(before, effects)
    val restored = effects.mapNotNull { (it as? Effect.Change)?.restores }.toSet()
    val deleted = undone.mapNotNull { (it as? DeleteTask)?.id }.toSet()
    val losesNothing = later.filterIsInstance<Effect.Change>().none { change ->
        change.restores in restored || (change as? SaveItem)?.item?.taskId in deleted
    }
    val result = now.after(undone)
    val stepsFit = undone.mapNotNull { (it as? SaveItem)?.item?.taskId }.all { id ->
        result.find(id) != null && result.checklist.of(id).size <= ChecklistItem.MAX_PER_TASK
    }
    return losesNothing && stepsFit
}

/** What the undo of this change writes as a whole. */
private val Effect.Change.restores: Any?
    get() = when (this) {
        is SaveTask -> task.id
        is DeleteTask -> id
        is SaveItem -> item.id
        is DeleteItem -> id
        is SaveDay -> SaveDay::class
        // These are only ever added, so they never write over a later change.
        is AddPush, is RemovePush, is CloseDay -> null
    }

internal fun State.find(id: TaskId): Task? = tasks.find { it.id == id }

private fun State.openTasks(ids: List<TaskId>): List<Task> =
    ids.distinct().mapNotNull { openTask(it) }

internal fun State.openTask(id: TaskId): Task? = find(id)?.takeIf { it.status == TaskStatus.Open }

internal fun Task.closed(status: TaskStatus): Task = copy(status = status, needsDecision = false)
