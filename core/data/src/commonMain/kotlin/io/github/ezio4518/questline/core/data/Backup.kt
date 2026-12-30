package io.github.ezio4518.questline.core.data

import io.github.ezio4518.questline.core.rules.Command
import io.github.ezio4518.questline.core.sync.Account
import io.github.ezio4518.questline.core.sync.ServerLook
import io.github.ezio4518.questline.core.sync.Session
import io.github.ezio4518.questline.core.sync.SyncEngine
import io.github.ezio4518.questline.core.sync.SyncOutcome
import io.github.ezio4518.questline.core.sync.SyncProblem
import io.github.ezio4518.questline.core.sync.User
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** How often to [Backup.follow] while the user looks at the list. */
val WHILE_LOOKING = 10.seconds

/** A user who opens the app offline must not wait for long. */
private val LONGEST_WAIT = 3.seconds

/** The answer comes from another service, which can be slow or blocked while our server is not. */
private val LONGEST_WAIT_FOR_STOPS = 1.seconds

/** @property syncedAt the last time that everything on this phone was also on the server. */
data class BackupState(
    val user: User? = null,
    val isRunning: Boolean = false,
    val syncedAt: Instant? = null,
    val problem: SyncProblem? = null
) {
    /** The login has ended, and nothing can go to the server until the next one. */
    val isOver: Boolean get() = problem == SyncProblem.SIGNED_OUT
}

/** @property userId whose sync had the [problem]. */
internal data class SyncProgress(
    val running: Int = 0,
    val problem: SyncProblem? = null,
    val userId: String? = null
) {
    fun problemOf(session: Session): SyncProblem? = when {
        session.isOver -> SyncProblem.SIGNED_OUT
        // A new login has solved it.
        problem == SyncProblem.SIGNED_OUT || userId != session.userId -> null
        else -> problem
    }
}

/**
 * Keeps the server and this phone the same while somebody is signed in.
 *
 * @param scope lives as long as the app, so a sync ends properly when nobody waits for it any more.
 */
class Backup(
    private val account: Account,
    private val engine: SyncEngine,
    private val quests: Quests,
    private val scope: CoroutineScope,
    private val stops: RemoteStops,
    private val clock: Clock = Clock.System,
    time: TimeSource = TimeSource.Monotonic
) {
    private val progress = MutableStateFlow(SyncProgress())
    private val rest = Rest(time)

    val isOn: Flow<Boolean> =
        account.session.map { it != null && !it.isOver }.distinctUntilChanged()

    val state: Flow<BackupState> = combine(
        account.session,
        progress,
        stops.stopped.map { Stoppable.SYNC in it }.distinctUntilChanged()
    ) { session, progress, isStopped ->
        if (session == null) {
            BackupState()
        } else {
            val problem = progress.problemOf(session).takeUnless { it == SyncProblem.PAUSED }
            BackupState(
                user = User(session.userId, session.email),
                isRunning = progress.running > 0,
                syncedAt = session.syncedAt,
                problem = problem ?: SyncProblem.PAUSED.takeIf { isStopped }
            )
        }
    }.distinctUntilChanged()

    /** @return null when nobody is signed in. */
    suspend fun sync(): SyncOutcome? = scope.async { run() }.await()

    /**
     * To be called before the day is opened by the user. The alarm of the notices can open it earlier,
     * without the server. A task that was moved or done on another phone still wins afterwards.
     *
     * @return null also when it took too long. The sync goes on then.
     */
    suspend fun syncBeforeTheDay(): SyncOutcome? = withTimeoutOrNull(LONGEST_WAIT) { sync() }

    /** Brings what another device changed. Costs one small request when there is nothing new. */
    suspend fun catchUp() {
        val userId = account.session.first()?.takeUnless { it.isOver }?.userId ?: return
        if (rest.isOn(userId) || stops.isStopped(Stoppable.SYNC)) return
        when (val look = scope.async { engine.look(userId) }.await()) {
            ServerLook.HasNews -> sync()
            // The server answers again, so what waited can go out now.
            ServerLook.HasNoNews -> if (progress.value.problem != null) sync() else rest.end()
            is ServerLook.Failed -> rest.after(look.problem, userId)
        }
    }

    /** Catches up [every] so often, for as long as the caller waits. */
    suspend fun follow(every: Duration) {
        while (true) {
            catchUp()
            delay(every)
        }
    }

    /** An answer that comes too late for this sync counts for the next one. */
    private suspend fun askForStops() {
        val question = scope.launch { stops.refresh() }
        withTimeoutOrNull(LONGEST_WAIT_FOR_STOPS) { question.join() }
    }

    private suspend fun run(): SyncOutcome? {
        val userId = account.session.first()?.userId ?: return null
        progress.update { it.copy(running = it.running + 1) }
        var outcome: SyncOutcome? = null
        try {
            askForStops()
            outcome = if (stops.isStopped(Stoppable.SYNC)) {
                SyncOutcome.Failed(SyncProblem.PAUSED)
            } else {
                engine.sync(userId)
            }
        } finally {
            val problem = (outcome as? SyncOutcome.Failed)?.problem
            progress.update { SyncProgress(it.running - 1, problem, userId) }
        }
        when (outcome) {
            is SyncOutcome.Done -> {
                rest.end()
                account.synced(userId, clock.now())
            }

            is SyncOutcome.Failed -> rest.after(outcome.problem, userId)
        }
        // What came in can be from before today, also when the rest of the sync failed.
        if (outcome.received > 0) quests.send(Command.StartDay, Surface.SYNC)
        return outcome
    }
}
