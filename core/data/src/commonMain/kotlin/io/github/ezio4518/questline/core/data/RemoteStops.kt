package io.github.ezio4518.questline.core.data

import kotlin.concurrent.Volatile
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** The free plan of the source counts the questions, and the panel would ask all day. */
private val BETWEEN_QUESTIONS = 1.hours

/** An ad blocker can keep the source away for good, and each question then takes until its timeout. */
private val AFTER_NO_ANSWER = 1.minutes

/** What we can turn off without an update. [key] is the name of its flag, see `docs/flags.md`. */
enum class Stoppable(val key: String) {
    PANEL("stop-panel"),
    SYNC("stop-sync"),
    RECORDING("stop-recording")
}

/** Port for the place where we say what has to stop. */
interface StopSource {
    /** Starts with the last answer that this phone got, and with nothing before the first one. */
    val stopped: Flow<Set<Stoppable>>

    /** @return whether an answer came. */
    suspend fun refresh(): Boolean
}

/**
 * Turns off a part of the app that does harm. The source belongs to the analytics, so for a user who
 * doesn't share the usage nothing is asked and nothing stops.
 */
class RemoteStops(
    settings: SettingsRepository,
    private val source: StopSource,
    private val time: TimeSource = TimeSource.Monotonic
) {
    @Volatile
    private var nextQuestion: TimeMark? = null

    private val isAllowed = settings.settings.map { it.shareUsage }.distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    val stopped: Flow<Set<Stoppable>> = isAllowed
        .flatMapLatest { if (it) source.stopped else flowOf(emptySet()) }
        .distinctUntilChanged()

    suspend fun isStopped(part: Stoppable): Boolean = part in stopped.first()

    /** To be called often. It asks only when the last answer is old. */
    suspend fun refresh() {
        if (nextQuestion?.hasNotPassedNow() == true || !isAllowed.first()) return
        val pause = if (source.refresh()) BETWEEN_QUESTIONS else AFTER_NO_ANSWER
        nextQuestion = time.markNow() + pause
    }
}
