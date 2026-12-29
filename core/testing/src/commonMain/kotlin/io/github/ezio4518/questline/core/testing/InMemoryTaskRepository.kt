package io.github.ezio4518.questline.core.testing

import io.github.ezio4518.questline.core.data.Decision
import io.github.ezio4518.questline.core.data.TaskRepository
import io.github.ezio4518.questline.core.data.keepsClosedSince
import io.github.ezio4518.questline.core.model.PushEvent
import io.github.ezio4518.questline.core.model.Settings
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.model.TaskStatus
import io.github.ezio4518.questline.core.rules.Command
import io.github.ezio4518.questline.core.rules.Effect
import io.github.ezio4518.questline.core.rules.RuleContext
import io.github.ezio4518.questline.core.rules.State
import io.github.ezio4518.questline.core.rules.after
import io.github.ezio4518.questline.core.rules.decide
import io.github.ezio4518.questline.core.rules.undo
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/** The real rules without a database. [beforeSaving] can wait or fail, as a slow or full disk does. */
class InMemoryTaskRepository(start: State = State()) : TaskRepository {
    override val state = MutableStateFlow(start.asStored())
    private val pushes = MutableStateFlow(start.pushes)

    var beforeSaving: suspend () -> Unit = {}

    override fun pushHistory(id: TaskId): Flow<List<PushEvent>> =
        pushes.map { all -> all.filter { it.taskId == id }.sortedBy { it.at } }

    override suspend fun run(command: Command, settings: Settings, context: RuleContext): Decision {
        val before = state.value.copy(settings = settings)
        val effects = decide(before, command, context)
        save(effects.filterIsInstance<Effect.Change>(), context.now.instant)
        return Decision(command, before, effects, context.now.today)
    }

    override suspend fun undo(decision: Decision, at: Instant) =
        save(undo(decision.before, decision.effects), at)

    override suspend fun save(changes: List<Effect.Change>, at: Instant) {
        beforeSaving()
        val next = state.value.copy(pushes = pushes.value).after(changes)
        pushes.value = next.pushes
        state.value = next.asStored()
    }
}

/** Without what the real one leaves out too. */
private fun State.asStored(): State {
    val since = day.keepsClosedSince()
    val kept = tasks.filter { task -> task.status.closedAt?.let { it >= since } ?: true }
    val ids = kept.map { it.id }.toSet()
    return copy(
        tasks = kept,
        checklist = checklist.filter {
            it.taskId in ids
        },
        pushes = emptyList()
    )
}

private val TaskStatus.closedAt: Instant?
    get() = when (this) {
        TaskStatus.Open -> null
        is TaskStatus.Done -> at
        is TaskStatus.Dropped -> at
    }
