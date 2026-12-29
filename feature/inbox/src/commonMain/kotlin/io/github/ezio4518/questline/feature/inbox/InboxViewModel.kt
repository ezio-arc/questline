package io.github.ezio4518.questline.feature.inbox

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.ezio4518.questline.core.data.CommandResult
import io.github.ezio4518.questline.core.data.Connections
import io.github.ezio4518.questline.core.data.InboxRepository
import io.github.ezio4518.questline.core.data.Quests
import io.github.ezio4518.questline.core.model.InboxItemId
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.rules.Command
import io.github.ezio4518.questline.core.rules.SaveTask
import io.github.ezio4518.questline.feature.components.asScreenState
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class InboxViewModel(
    private val inbox: InboxRepository,
    private val connections: Connections,
    private val quests: Quests,
    private val clock: Clock = Clock.System,
    worker: CoroutineDispatcher = Dispatchers.Default
) : ViewModel() {
    private val oneAtATime = Mutex()
    private val dismissed = MutableStateFlow<InboxRowState?>(null)

    val state: StateFlow<InboxState?> = combine(
        inbox.waiting,
        connections.state,
        dismissed
    ) { items, connections, dismissed ->
        InboxState(
            items = items.map { it.toRowState() },
            isConnected = connections.any { it.name != null },
            needCare = connections.filter { it.needsCare }.map { it.source },
            dismissed = dismissed
        )
    }.asScreenState(viewModelScope, worker)

    fun refresh() {
        viewModelScope.launch { connections.refresh() }
    }

    fun planToday(id: InboxItemId) = add(id, toVault = false)

    fun keepInVault(id: InboxItemId) = add(id, toVault = true)

    fun dismiss(item: InboxRowState) {
        viewModelScope.launch {
            inbox.dismiss(item.id, clock.now())
            dismissed.value = item
        }
    }

    fun undoDismiss() {
        val item = dismissed.value ?: return
        dismissed.value = null
        viewModelScope.launch { inbox.restore(item.id, clock.now()) }
    }

    /** A second tap finds the item gone from the list and does nothing. */
    private fun add(id: InboxItemId, toVault: Boolean) {
        dismissed.value = null
        viewModelScope.launch {
            // A task without its link to the item would leave the item in the list.
            withContext(NonCancellable) {
                oneAtATime.withLock {
                    val item = inbox.waiting.first().find { it.id == id } ?: return@withLock
                    val task = item.toNewTask(if (toVault) null else quests.today())
                    quests.send(Command.Add(task)).addedTask()
                        ?.let { inbox.taken(id, it, clock.now()) }
                }
            }
        }
    }
}

private fun CommandResult.addedTask(): TaskId? = (this as? CommandResult.Saved)
    ?.decision?.effects?.firstNotNullOfOrNull { (it as? SaveTask)?.task?.id }
