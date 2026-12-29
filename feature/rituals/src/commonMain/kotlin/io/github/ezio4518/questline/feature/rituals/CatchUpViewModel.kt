package io.github.ezio4518.questline.feature.rituals

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.ezio4518.questline.core.data.CommandResult
import io.github.ezio4518.questline.core.data.Quests
import io.github.ezio4518.questline.core.data.Snapshot
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.model.TaskStatus
import io.github.ezio4518.questline.core.rules.Command
import io.github.ezio4518.questline.feature.components.Section
import io.github.ezio4518.questline.feature.components.asScreenState
import io.github.ezio4518.questline.feature.components.toRowState
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

/** @property days what is left to look at, by the day it was planned for. The oldest comes first. */
@Immutable
data class CatchUpState(val today: LocalDate, val days: List<Section<LocalDate>>) {
    val count: Int get() = days.sumOf { it.tasks.size }

    /** Every task is done, or went somewhere else. */
    val isDecided: Boolean get() = days.all { day -> day.tasks.all { it.isDone } }
}

/** A task that went to another day, to the Vault or away is decided on. A done one stays to see. */
internal fun catchUpState(
    snapshot: Snapshot,
    tasksByDay: Map<LocalDate, List<TaskId>>
): CatchUpState {
    val today = snapshot.now.today
    val tasks = snapshot.state.tasks.associateBy { it.id }
    val days = tasksByDay.map { (day, ids) ->
        val left = ids.mapNotNull(tasks::get).filter { task ->
            val isHere = task.plannedDate?.let { it <= today } ?: false
            isHere && task.status !is TaskStatus.Dropped
        }
        Section(day, left.map { it.toRowState(today) })
    }
    return CatchUpState(today, days.filter { it.tasks.isNotEmpty() })
}

/**
 * @param onShow hears once how many days were missed, and how many tasks they left behind. The days
 * are null when nobody knows.
 */
class CatchUpViewModel(
    private val quests: Quests,
    private val missed: MissedDays,
    private val onShow: suspend (missedDays: Int?, tasks: Int) -> Unit = { _, _ -> },
    worker: CoroutineDispatcher = Dispatchers.Default
) : ViewModel() {
    private val isLeaving = MutableStateFlow(false)

    /** On its way out, the page keeps the tasks that it had last. */
    val state: StateFlow<CatchUpState?> =
        combine(quests.snapshots, missed.tasksByDay, isLeaving) { snapshot, tasksByDay, isLeaving ->
            tasksByDay?.takeUnless { isLeaving }?.let { catchUpState(snapshot, it) }
        }.filterNotNull().asScreenState(viewModelScope, worker)

    /** To be called when the tasks are on the screen, also again. */
    fun shown() {
        val tasks = state.value?.count ?: return
        if (missed.isFirstLook()) viewModelScope.launch { onShow(missed.missedDays, tasks) }
    }

    fun moveAllToToday() = finish(Command::MoveAllToToday)

    fun sendAllToVault() = finish(Command::SendAllToVault)

    private fun finish(command: (List<TaskId>) -> Command) {
        if (isLeaving.value) return
        isLeaving.value = true
        val ids = state.value?.days.orEmpty().flatMap { it.tasks }.map { it.id }
        viewModelScope.launch {
            val isSaved = quests.send(command(ids)) is CommandResult.Saved
            if (isSaved) missed.close() else isLeaving.value = false
        }
    }
}
