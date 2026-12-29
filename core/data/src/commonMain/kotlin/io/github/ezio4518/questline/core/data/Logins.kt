package io.github.ezio4518.questline.core.data

import io.github.ezio4518.questline.core.connect.ConnectException
import io.github.ezio4518.questline.core.connect.ConnectProblem
import io.github.ezio4518.questline.core.connect.Connection
import io.github.ezio4518.questline.core.connect.ConnectionStore
import io.github.ezio4518.questline.core.model.InboxSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What [store] has, read once. Nothing is written before it could be read, or a token gets lost. */
internal class Logins(private val store: ConnectionStore) {
    private val opening = Mutex()
    private val mutableAll = MutableStateFlow<List<Connection>?>(null)

    /** Null until the store could be read. */
    val all: StateFlow<List<Connection>?> = mutableAll.asStateFlow()

    /** @return null when the store doesn't open. The next call tries again. */
    suspend fun read(): List<Connection>? = opening.withLock {
        mutableAll.value ?: store.read()?.also { mutableAll.value = it }
    }

    suspend fun of(source: InboxSource): Connection? = readable().find { it.source == source }

    /** @param connection null removes the login. */
    suspend fun replace(source: InboxSource, connection: Connection?) =
        write(readable().filter { it.source != source } + listOfNotNull(connection))

    suspend fun removeAll() = write(emptyList())

    /** For a login that only got another form. It counts from now on, saved or not. */
    suspend fun renew(connection: Connection) {
        val renewed = readable().map { if (it.source == connection.source) connection else it }
        store.write(renewed)
        mutableAll.value = renewed
    }

    private suspend fun readable() = read() ?: throw ConnectException(ConnectProblem.NOT_SAVED)

    private suspend fun write(connections: List<Connection>) {
        if (!store.write(connections)) throw ConnectException(ConnectProblem.NOT_SAVED)
        mutableAll.value = connections
    }
}
