package io.github.ezio4518.questline.core.data

import io.github.ezio4518.questline.core.logging.Logger
import io.github.ezio4518.questline.core.logging.error
import io.github.ezio4518.questline.core.model.PushEvent
import io.github.ezio4518.questline.core.model.Settings
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.rules.Command
import io.github.ezio4518.questline.core.rules.Now
import io.github.ezio4518.questline.core.rules.RuleContext
import io.github.ezio4518.questline.core.rules.State
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.uuid.Uuid
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

/** The tasks and the clock at one moment. */
data class Snapshot(val state: State, val now: Now)

/**
 * Who sent a command.
 *
 * @property canSpeak whether it can tell the user that something went wrong. The app does that for the
 * others.
 */
enum class Surface(val canSpeak: Boolean) {
    APP(true),
    PANEL(true),
    SHARE(true),
    NOTIFICATION(false),
    SYNC(false)
}

/** How a change ended. Everybody who cares hears of it through [Quests.results]. */
sealed interface CommandResult {
    val surface: Surface

    data class Saved(val decision: Decision, override val surface: Surface) : CommandResult

    /** Nothing was saved, for example because the phone's storage is full. */
    data class Failed(override val surface: Surface) : CommandResult
}

/**
 * What the screens, the panel and notifications talk to. It adds the clock and new ids to the
 * rules, and tells everybody what happened.
 *
 * @param scope lives as long as the app. A change is saved to its end, and everybody hears of it,
 * even when the screen that asked for it is gone.
 */
class Quests(
    private val repository: TaskRepository,
    private val settings: SettingsRepository,
    private val scope: CoroutineScope,
    private val logger: Logger,
    private val clock: Clock = Clock.System,
    private val zone: () -> TimeZone = TimeZone::currentSystemDefault
) {
    private val ruleSettings = settings.settings.map { it.rules }.distinctUntilChanged()
    private val oneAtATime = Mutex()
    private val mutableResults = MutableSharedFlow<CommandResult>(extraBufferCapacity = BUFFER)

    /** An Undo that worked is not in here, because it is no news that a command did something. */
    val results: SharedFlow<CommandResult> = mutableResults.asSharedFlow()

    /** Again after every change, and every minute for the texts that count down. */
    val snapshots: Flow<Snapshot> =
        combine(repository.state, ruleSettings, everyMinute()) { state, settings, _ ->
            Snapshot(state.copy(settings = settings), now(settings))
        }.untilItCanBeRead()

    fun pushHistory(id: TaskId): Flow<List<PushEvent>> =
        repository.pushHistory(id).untilItCanBeRead()

    suspend fun today(): LocalDate = now(ruleSettings.first()).today

    /**
     * Commands are carried out in the order in which they were sent. A caller that waits for
     * something first loses its place, and a later tap of the user can overtake it.
     */
    suspend fun send(command: Command, surface: Surface = Surface.APP): CommandResult =
        sendForToday(surface) { command }

    /** [command] gets the day it is carried out on, so nobody has to ask for it first. */
    suspend fun sendForToday(
        surface: Surface = Surface.APP,
        command: (today: LocalDate) -> Command
    ): CommandResult = oneByOne(mutableResults::emit) {
        var kind = ChangeKind.OTHER
        attempt(surface, { kind }) {
            // Not the defaults when they can't be read. Those could move the user's tasks.
            val rules = settings.read().rules
            val now = now(rules)
            val known = command(now.today).also { kind = it.kind }
            val context = RuleContext(now) { Uuid.random().toString() }
            repository.run(known, rules, context)
        }
    }

    /**
     * Takes [decision] back. It fits only a short time after it, as the 5 second Undo does.
     *
     * @return whether it worked. Only when it didn't, everybody hears of it.
     */
    suspend fun undo(decision: Decision, surface: Surface = Surface.APP): Boolean = oneByOne(
        tell = { if (it is CommandResult.Failed) mutableResults.emit(it) }
    ) {
        attempt(surface, { ChangeKind.UNDO }) {
            decision.also { repository.undo(it, clock.now()) }
        }
    } is CommandResult.Saved

    /** Opens the day now, and again at each day boundary for as long as the caller waits. */
    suspend fun keepDayOpen() {
        var opened: LocalDate? = null
        combine(ruleSettings, everyMinute()) { settings, _ -> now(settings).today }
            .collect { today ->
                // When it fails, the next minute tries again.
                if (today != opened && send(Command.OpenApp) is CommandResult.Saved) opened = today
            }
    }

    // Undispatched, so that the place in the queue is taken before the caller goes on. Told before
    // the next one gets its turn, or a later change could be heard of first.
    private suspend fun oneByOne(
        tell: suspend (CommandResult) -> Unit,
        change: suspend () -> CommandResult
    ): CommandResult = scope.async(start = CoroutineStart.UNDISPATCHED) {
        oneAtATime.withLock { change().also { tell(it) } }
    }.await()

    // Room has no common exception type for all the ways in which saving can fail.
    @Suppress("TooGenericExceptionCaught")
    private suspend fun attempt(
        surface: Surface,
        kind: () -> ChangeKind,
        change: suspend () -> Decision
    ): CommandResult = try {
        CommandResult.Saved(change(), surface)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logger.error(Event.CHANGE_NOT_SAVED, e) {
            put(EventField.SURFACE, surface)
            put(EventField.CHANGE, kind())
        }
        CommandResult.Failed(surface)
    }

    /** A screen without tasks is better than an app that crashes at every start. */
    private fun <T> Flow<T>.untilItCanBeRead(): Flow<T> = retryWhen { e, attempt ->
        if (e !is Exception) return@retryWhen false
        if (attempt == 0L) logger.error(Event.TASKS_NOT_READ, e)
        delay(READ_AGAIN)
        true
    }

    private fun now(settings: Settings) = Now(clock.now(), zone(), settings.dayBoundary)

    private fun everyMinute(): Flow<Unit> = flow {
        while (true) {
            emit(Unit)
            val intoTheMinute = clock.now().toEpochMilliseconds().mod(MINUTE_MS)
            delay((MINUTE_MS - intoTheMinute).milliseconds)
        }
    }

    private companion object {
        const val BUFFER = 64
        val MINUTE_MS = 1.minutes.inWholeMilliseconds
        val READ_AGAIN = 5.seconds
    }
}

/** What the log says about a change that got lost. */
private enum class ChangeKind { NEW_DAY, NEW_TASK, DONE, DETAILS, UNDO, OTHER }

private val Command.kind: ChangeKind
    get() = when (this) {
        Command.StartDay, Command.OpenApp -> ChangeKind.NEW_DAY
        is Command.Add, is Command.Duplicate -> ChangeKind.NEW_TASK
        is Command.Complete, is Command.FinishedOutside -> ChangeKind.DONE
        is Command.Edit, is Command.AddItem, is Command.OnItem -> ChangeKind.DETAILS
        else -> ChangeKind.OTHER
    }
