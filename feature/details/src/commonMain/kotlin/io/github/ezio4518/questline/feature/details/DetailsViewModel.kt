package io.github.ezio4518.questline.feature.details

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.ezio4518.questline.core.data.CommandResult
import io.github.ezio4518.questline.core.data.Quests
import io.github.ezio4518.questline.core.model.ChecklistItemId
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.rules.Command
import io.github.ezio4518.questline.core.rules.TaskDetails
import io.github.ezio4518.questline.feature.components.asScreenState
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** Everything about the task [id]. */
class DetailsViewModel(
    private val id: TaskId,
    private val quests: Quests,
    worker: CoroutineDispatcher = Dispatchers.Default
) : ViewModel() {
    val state: StateFlow<DetailsState?> =
        combine(quests.snapshots, quests.pushHistory(id)) { snapshot, pushes ->
            detailsState(id, snapshot, pushes)
        }.asScreenState(viewModelScope, worker)

    /** @param onSaved is not called after a failure, so what the user typed can stay. */
    fun edit(onSaved: () -> Unit = {}, change: (TaskDetails) -> TaskDetails) =
        send(Command.Edit(id, change)) { if (it is CommandResult.Saved) onSaved() }

    /** @param onFail nothing was saved, so what the user typed is still needed. */
    fun addStep(title: String, onFail: () -> Unit = {}) =
        send(Command.AddItem(id, title.trim())) { if (it is CommandResult.Failed) onFail() }

    fun tickStep(step: ChecklistItemId, done: Boolean) = send(Command.TickItem(step, done))

    fun removeStep(step: ChecklistItemId) = send(Command.RemoveItem(step))

    /** Nothing may come before [Quests.send], because it would end together with the screen. */
    private fun send(command: Command, onResult: (CommandResult) -> Unit = {}) {
        viewModelScope.launch { onResult(quests.send(command)) }
    }
}
