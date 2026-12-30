package io.github.ezio4518.questline.feature.settings

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.ezio4518.questline.core.connect.ConnectProblem
import io.github.ezio4518.questline.core.connect.Login
import io.github.ezio4518.questline.core.data.ConnectionState
import io.github.ezio4518.questline.core.data.Connections
import io.github.ezio4518.questline.core.model.InboxSource
import io.github.ezio4518.questline.feature.components.asScreenState
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * @property open the service whose form is open.
 * @property isBusy the login in the form is being checked.
 * @property problem why that login was not accepted.
 */
@Immutable
data class ConnectionsState(
    val all: List<ConnectionState> = emptyList(),
    val open: InboxSource? = null,
    val isBusy: Boolean = false,
    val problem: ConnectProblem? = null
)

@Immutable
class ConnectionActions(
    val onOpen: (InboxSource) -> Unit = {},
    val onClose: () -> Unit = {},
    val onConnect: (InboxSource, Login) -> Unit = { _, _ -> },
    val onDisconnect: (InboxSource) -> Unit = {},
    val onLinkOpen: (String) -> Unit = {}
)

class ConnectionsViewModel(
    private val connections: Connections,
    worker: CoroutineDispatcher = Dispatchers.Default
) : ViewModel() {
    private class Form(
        val source: InboxSource,
        val isBusy: Boolean = false,
        val problem: ConnectProblem? = null
    )

    private val form = MutableStateFlow<Form?>(null)
    private var connecting: Job? = null

    val state: StateFlow<ConnectionsState?> = combine(connections.state, form) { all, form ->
        ConnectionsState(all, form?.source, form?.isBusy == true, form?.problem)
    }.asScreenState(viewModelScope, worker)

    fun open(source: InboxSource) {
        form.value = Form(source)
    }

    /** Somebody who closes the form while it checks the login doesn't want the connection. */
    fun close() {
        connecting?.cancel()
        form.value = null
    }

    /** The form closes when it worked, unless the user closed it or opened another one by then. */
    fun connect(source: InboxSource, login: Login) {
        if (form.value?.isBusy == true) return
        val busy = Form(source, isBusy = true)
        form.value = busy
        connecting = viewModelScope.launch {
            val problem = connections.connect(source, login)
            form.compareAndSet(busy, problem?.let { Form(source, problem = it) })
        }
    }

    /** When it doesn't work, the state of the connection says so. */
    fun disconnect(source: InboxSource) {
        viewModelScope.launch { connections.disconnect(source) }
    }
}
