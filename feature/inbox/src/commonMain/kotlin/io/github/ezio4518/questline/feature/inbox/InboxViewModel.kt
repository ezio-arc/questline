package io.github.ezio4518.questline.feature.inbox

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.ezio4518.questline.core.data.Connections
import io.github.ezio4518.questline.core.data.InboxRepository
import io.github.ezio4518.questline.core.data.Quests
import io.github.ezio4518.questline.core.model.InboxItemId
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.rules.Command
import io.github.ezio4518.questline.feature.components.asScreenState
import kotlin.time.Clock
import kotlin.uuid.Uuid
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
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

    val state: StateFlow<InboxState?> = combine(
        inbox.waiting,
        connections.state
    ) { items, connections ->
        InboxState(
            items = items.map { it.toRowState() },
            isConnected = connections.any { it.name != null },
            needCare = connections.filter { it.needsCare }.map { it.source }
        )
    }.asScreenState(viewModelScope, worker)

    fun refresh() {
        viewModelScope.launch { connections.refresh() }
    }

    fun planToday(id: InboxItemId) = add(id, toVault = false)

    fun keepInVault(id: InboxItemId) = add(id, toVault = true)

    fun dismiss(id: InboxItemId) {
        viewModelScope.launch { inbox.dismiss(id, clock.now()) }
    }

    /** Takes [dismiss] back. */
    fun restore(id: InboxItemId) {
        viewModelScope.launch { inbox.restore(id, clock.now()) }
    }

    /** A second tap finds the item gone from the list and does nothing. */
    private fun add(id: InboxItemId, toVault: Boolean) {
        viewModelScope.launch {
            // A link without its task would be of no use to anybody.
            withContext(NonCancellable) {
                oneAtATime.withLock {
                    val item = inbox.waiting.first().find { it.id == id } ?: return@withLock
                    val task = item.toNewTask(if (toVault) null else quests.today())
                    val taskId = TaskId(Uuid.random().toString())
                    inbox.taken(id, taskId, clock.now())
                    quests.send(Command.Add(task.copy(id = taskId)))
                }
            }
        }
    }
}
