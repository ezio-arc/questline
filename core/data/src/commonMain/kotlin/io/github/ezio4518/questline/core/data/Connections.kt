package io.github.ezio4518.questline.core.data

import io.github.ezio4518.questline.core.connect.ConnectException
import io.github.ezio4518.questline.core.connect.ConnectProblem
import io.github.ezio4518.questline.core.connect.Connection
import io.github.ezio4518.questline.core.connect.ConnectionStore
import io.github.ezio4518.questline.core.connect.Connector
import io.github.ezio4518.questline.core.connect.Login
import io.github.ezio4518.questline.core.logging.Logger
import io.github.ezio4518.questline.core.logging.error
import io.github.ezio4518.questline.core.logging.warn
import io.github.ezio4518.questline.core.model.InboxSource
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private val EVERY = 15.minutes

/** The app and the panel can open many times in a minute, and the services count the questions. */
private val BETWEEN_LOOKS = 1.minutes

/** Without a network, nothing was asked, and it can come back at any moment. */
private val AFTER_OFFLINE = 1.minutes

/**
 * @property name how the service calls the user. Null while there is no connection.
 * @property problem of the last look, or [ConnectProblem.NOT_SAVED] when a disconnect failed after it.
 */
data class ConnectionState(
    val source: InboxSource,
    val name: String? = null,
    val problem: ConnectProblem? = null
)

/**
 * The logins of this device to other services, and what they bring into the inbox.
 *
 * @param scope lives as long as the app, so a look ends properly when nobody waits for it any more.
 * @param time has to go on while the device sleeps, or a look from long ago seems to be a new one.
 */
class Connections(
    private val connectors: List<Connector>,
    store: ConnectionStore,
    inbox: InboxRepository,
    quests: Quests,
    private val scope: CoroutineScope,
    private val logger: Logger,
    clock: Clock = Clock.System,
    private val time: TimeSource = TimeSource.Monotonic
) {
    private val oneAtATime = Mutex()
    private val logins = Logins(store)
    private val reader = InboxReader(inbox, quests, clock)
    private val problems = MutableStateFlow(emptyMap<InboxSource, ConnectProblem>())
    private var lookedAt: TimeMark? = null

    /** One for each service that the app can read. */
    val state: Flow<List<ConnectionState>> = flow {
        logins.read()
        emitAll(
            combine(logins.all, problems) { logins, problems ->
                connectors.map { connector ->
                    val source = connector.source
                    val connection = logins?.find { it.source == source }
                    ConnectionState(
                        source = source,
                        name = connection?.name,
                        problem = problems[source].takeIf { connection != null }
                    )
                }
            }
        )
    }.distinctUntilChanged()

    val isOn: Flow<Boolean> =
        state.map { all -> all.any { it.name != null } }.distinctUntilChanged()

    /**
     * Only a caller that still waits when the service has answered gets the connection.
     *
     * @return why it didn't work, or null.
     */
    suspend fun connect(source: InboxSource, login: Login): ConnectProblem? = attempt(
        Event.CONNECTION_NOT_CHANGED
    ) {
        val connector = connectors.first { it.source == source }
        val connection = connector.connect(login)
        oneAtATime.withLock {
            withContext(NonCancellable) {
                // Before the new token is saved, so that a failure leaves the old login as it was.
                logins.of(source)?.let { reader.leave(it, connector, connection) }
                logins.replace(source, connection)
                problems.update { it - source }
                lookedAt = null
            }
        }
        scope.launch { refresh() }
        null
    }

    /** @return why it didn't work, or null. The tasks stay, and so does what the user dismissed. */
    suspend fun disconnect(source: InboxSource): ConnectProblem? = alone {
        attempt(Event.CONNECTION_NOT_CHANGED) {
            val connector = connectors.first { it.source == source }
            logins.of(source)?.let { reader.leave(it, connector) }
            logins.replace(source, null)
            problems.update { it - source }
            null
        }?.also { problems.update { it + (source to ConnectProblem.NOT_SAVED) } }
    }

    /**
     * For somebody who takes everything off this device. The tokens go first, also those that can't be
     * read at the moment.
     *
     * @return why it didn't work, or null.
     */
    suspend fun disconnectAll(): ConnectProblem? = alone {
        attempt(Event.CONNECTION_NOT_CHANGED) {
            val old = logins.read().orEmpty()
            logins.removeAll()
            problems.value = emptyMap()
            for (connection in old) {
                connectors.find { it.source == connection.source }
                    ?.let { reader.leave(connection, it) }
            }
            null
        }
    }

    /** To be called often. It asks only when the last look is a while ago. */
    suspend fun refresh() = alone {
        if (lookedAt?.let { it.elapsedNow() < BETWEEN_LOOKS } == true) return@alone
        lookedAt = time.markNow()
        attempt(Event.INBOX_NOT_READ) {
            logins.read()?.forEach { look(it) }
            null
        }
        // Nobody was asked, so the next call may do it at once.
        if (logins.all.value == null || isOffline) lookedAt = null
    }

    /** Looks now and then again and again, for as long as the caller waits. */
    suspend fun follow() {
        while (true) {
            refresh()
            withTimeoutOrNull(EVERY) {
                problems.first { ConnectProblem.OFFLINE in it.values }
                delay(AFTER_OFFLINE)
            }
        }
    }

    private val isOffline get() = ConnectProblem.OFFLINE in problems.value.values

    private suspend fun <T> alone(block: suspend () -> T): T =
        scope.async { oneAtATime.withLock { block() } }.await()

    private suspend fun look(connection: Connection) {
        val source = connection.source
        val connector = connectors.find { it.source == source } ?: return
        val problem = attempt(Event.INBOX_NOT_READ, { log(source, it) }) {
            val current = connector.renewed(connection)
            if (current != connection) logins.renew(current)
            val ofItems = reader.look(connector, current)
            ofItems.forEach { log(source, it) }
            ConnectProblem.SOME_ITEMS.takeIf { ofItems.isNotEmpty() }
        }
        problems.update { if (problem == null) it - source else it + (source to problem) }
    }

    private fun log(source: InboxSource, problem: ConnectProblem) {
        if (problem == ConnectProblem.OFFLINE) return
        logger.warn(Event.INBOX_NOT_READ) {
            put(EventField.SOURCE, source)
            put(EventField.PROBLEM, problem)
        }
    }

    /**
     * @param block gives the problem that it knows of, or null.
     * @param onProblem hears of one that ended [block].
     */
    // The database has no common exception type for all the ways in which saving can fail.
    @Suppress("TooGenericExceptionCaught")
    private suspend fun attempt(
        event: Event,
        onProblem: (ConnectProblem) -> Unit = {},
        block: suspend () -> ConnectProblem?
    ): ConnectProblem? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: ConnectException) {
        onProblem(e.problem)
        e.problem
    } catch (e: Exception) {
        logger.error(event, e)
        ConnectProblem.OTHER
    }
}

/**
 * What leaves this device when somebody signs out and wants nothing to stay.
 *
 * @property tasksNotBackedUp how many tasks would be gone for good.
 * @property eraseTasks says no, and does nothing, while something isn't on the server yet. Only with
 * `evenIfOnlyHere`, the explicit wish of the user, it goes on.
 * @property disconnect comes after that. It also removes what a last look put into the inbox. It says
 * no when a token may still be here.
 */
class DeviceEraser(
    val tasksNotBackedUp: suspend () -> Int,
    val eraseTasks: suspend (evenIfOnlyHere: Boolean) -> Boolean,
    val disconnect: suspend () -> Boolean
) {
    constructor(connections: Connections, storage: Storage) : this(
        tasksNotBackedUp = storage::tasksNotBackedUp,
        eraseTasks = storage::erase,
        disconnect = { connections.disconnectAll() != ConnectProblem.NOT_SAVED }
    )
}
