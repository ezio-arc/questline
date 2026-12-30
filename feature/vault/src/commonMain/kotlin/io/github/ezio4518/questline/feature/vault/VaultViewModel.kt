package io.github.ezio4518.questline.feature.vault

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.ezio4518.questline.core.data.CommandResult
import io.github.ezio4518.questline.core.data.Quests
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.rules.AppDay
import io.github.ezio4518.questline.core.rules.Command
import io.github.ezio4518.questline.core.rules.QuickAdd
import io.github.ezio4518.questline.core.rules.inVault
import io.github.ezio4518.questline.core.rules.toNewTaskForVault
import io.github.ezio4518.questline.feature.components.TaskRowState
import io.github.ezio4518.questline.feature.components.asScreenState
import io.github.ezio4518.questline.feature.components.toRowState
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * @property tasks all the tasks without a day, the newest first.
 * @property notes of those tasks that have some.
 */
@Immutable
data class VaultState(
    val today: AppDay,
    val tasks: List<TaskRowState>,
    val notes: Map<TaskId, String> = emptyMap()
) {
    /** They are all in memory already, so the search needs no database. */
    fun matching(query: String): List<TaskRowState> = tasks.filter { task ->
        listOfNotNull(task.title, notes[task.id]).any {
            it.contains(query.trim(), ignoreCase = true)
        }
    }
}

class VaultViewModel(
    private val quests: Quests,
    worker: CoroutineDispatcher = Dispatchers.Default
) : ViewModel() {
    val state: StateFlow<VaultState?> = quests.snapshots
        .map { (state, now) ->
            val tasks = state.tasks.inVault()
            VaultState(
                today = now.day,
                tasks = tasks.map { it.toRowState(now.today) },
                notes = tasks.mapNotNull { task -> task.notes?.let { task.id to it } }.toMap()
            )
        }
        .asScreenState(viewModelScope, worker)

    /** @param onFail nothing was saved, so what the user typed is still needed. */
    fun add(typed: QuickAdd, onFail: () -> Unit = {}) {
        viewModelScope.launch {
            val result = quests.send(Command.Add(typed.toNewTaskForVault()))
            if (result is CommandResult.Failed) onFail()
        }
    }
}
