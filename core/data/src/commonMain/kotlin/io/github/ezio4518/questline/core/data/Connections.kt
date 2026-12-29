package io.github.ezio4518.questline.core.data

import io.github.ezio4518.questline.core.connect.ConnectException
import io.github.ezio4518.questline.core.connect.ConnectProblem
import io.github.ezio4518.questline.core.connect.Connection
import io.github.ezio4518.questline.core.connect.ConnectionStore
import io.github.ezio4518.questline.core.connect.Connector
import io.github.ezio4518.questline.core.connect.Login
import io.github.ezio4518.questline.core.connect.Outcome
import io.github.ezio4518.questline.core.logging.Logger
import io.github.ezio4518.questline.core.logging.error
import io.github.ezio4518.questline.core.logging.warn
import io.github.ezio4518.questline.core.model.InboxSource
import io.github.ezio4518.questline.core.rules.Command
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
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

private val EVERY = 15.minutes

/** The app and the panel can open many times in a minute, and the services count the questions. */
private val BETWEEN_LOOKS = 1.minutes

/**
 * @property name how the service calls the user. Null while there is no connection.
 * @property problem of the last look.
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
 */
class Connections(
    private val connectors: List<Connector>,
    private val store: ConnectionStore,
    private val inbox: InboxRepository,
    private val quests: Quests,
    private val scope: CoroutineScope,
    private val logger: Logger,
    private val clock: Clock = Clock.System,
    private val time: TimeSource = TimeSource.Monotonic
) {
    private val oneAtATime = Mutex()
    private val opening = Mutex()

    /** Null before the first read. */
    private val opened = MutableStateFlow<List<Connection>?>(null)
    private val problems = MutableStateFlow(emptyMap<InboxSource, ConnectProblem>())
    private var lookedAt: TimeMark? = null

    /** One for each service that the app can read. */
    val state: Flow<List<ConnectionState>> = flow {
        connections()
        emitAll(
            combine(opened, problems) { opened, problems ->
                connectors.map { connector ->
                    val source = connector.source
                    val connection = opened?.find { it.source == source }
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

    /** @return why it didn't work, or null. */
    suspend fun connect(source: InboxSource, login: Login): ConnectProblem? = alone {
        try {
            val connection = connectors.first { it.source == source }.connect(login)
            val old = connections().find { it.source == source }
            replace(source, connection)
            if (old != null && old.account != connection.account) removeWaiting(old)
            lookedAt = null
            scope.launch { refresh() }
            null
        } catch (e: ConnectException) {
            e.problem
        }
    }

    /** @return why it didn't work, or null. The tasks stay, and so does what the user dismissed. */
    suspend fun disconnect(source: InboxSource): ConnectProblem? = alone {
        try {
            val old = connections().find { it.source == source }
            replace(source, null)
            old?.let { removeWaiting(it) }
            null
        } catch (e: ConnectException) {
            e.problem
        }
    }

    /** For somebody who takes everything off this device. */
    suspend fun disconnectAll() = connectors.forEach { disconnect(it.source) }

    /** To be called often. It asks only when the last look is a while ago. */
    suspend fun refresh() = alone {
        if (lookedAt?.let { it.elapsedNow() < BETWEEN_LOOKS } == true) return@alone
        lookedAt = time.markNow()
        connections().forEach { look(it) }
    }

    /** Looks now and then again and again, for as long as the caller waits. */
    suspend fun follow() {
        while (true) {
            refresh()
            delay(EVERY)
        }
    }

    private suspend fun <T> alone(block: suspend () -> T): T =
        scope.async { oneAtATime.withLock { block() } }.await()

    private suspend fun connections(): List<Connection> = opening.withLock {
        opened.value ?: store.read().also { opened.value = it }
    }

    private suspend fun replace(source: InboxSource, connection: Connection?) {
        val all = connections().filter { it.source != source } + listOfNotNull(connection)
        if (!store.write(all)) throw ConnectException(ConnectProblem.NOT_SAVED)
        opened.value = all
        problems.update { it - source }
    }

    /** Another device that is still connected brings them back with its next look. */
    private suspend fun removeWaiting(connection: Connection) = inbox.left(
        inbox.waiting.first()
            .filter { it.source == connection.source && it.account == connection.account }
            .map { it.id },
        clock.now()
    )

    // The database has no common exception type for all the ways in which saving can fail.
    @Suppress("TooGenericExceptionCaught")
    private suspend fun look(connection: Connection) {
        val source = connection.source
        val connector = connectors.find { it.source == source } ?: return
        val problem = try {
            look(connector, connection)
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: ConnectException) {
            if (e.problem != ConnectProblem.OFFLINE) {
                logger.warn(Event.INBOX_NOT_READ) {
                    put(EventField.SOURCE, source)
                    put(EventField.PROBLEM, e.problem)
                }
            }
            e.problem
        } catch (e: Exception) {
            logger.error(Event.INBOX_NOT_READ, e)
            ConnectProblem.OTHER
        }
        problems.update { if (problem == null) it - source else it + (source to problem) }
    }

    private suspend fun look(connector: Connector, connection: Connection) {
        val open = connector.openItems(connection)
        inbox.found(open, clock.now())
        val ids = open.map { it.id }.toSet()
        for (followed in inbox.followed(connection.source, connection.account)) {
            val item = followed.item
            if (item.id in ids) continue
            val isOver = when (connector.outcomeOf(item, connection)) {
                // Without the tick, the item stays and the next look tries again.
                Outcome.DONE -> followed.taskId?.let {
                    quests.send(Command.FinishedOutside(it), Surface.SYNC) is CommandResult.Saved
                } ?: true

                Outcome.NOT_MINE -> true
                Outcome.STILL_OPEN, Outcome.UNKNOWN -> false
            }
            if (isOver) inbox.left(listOf(item.id), clock.now())
        }
    }
}

/**
 * What leaves this device when somebody signs out and wants nothing to stay.
 *
 * @property eraseTasks says no, and does nothing, while something isn't on the server yet.
 * @property disconnect comes after that. It also removes what a last look put into the inbox.
 */
class DeviceEraser(val eraseTasks: suspend () -> Boolean, val disconnect: suspend () -> Unit) {
    constructor(connections: Connections, storage: Storage) :
        this(storage::erase, connections::disconnectAll)
}
