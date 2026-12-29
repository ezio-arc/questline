package io.github.ezio4518.questline.core.data

import io.github.ezio4518.questline.core.sync.SyncProblem
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** A server that is busy for a moment answers again soon after. */
private val FIRST_REST = 30.seconds
private val LONGEST_REST = 5.minutes

/** How long nobody looks for news after a problem that the next look would meet again. */
internal class Rest(private val time: TimeSource) {
    private data class Pause(val userId: String, val length: Duration, val end: TimeMark)

    private val pause = MutableStateFlow<Pause?>(null)

    fun isOn(userId: String): Boolean =
        pause.value?.let { it.userId == userId && it.end.hasNotPassedNow() } ?: false

    /** Each further problem makes it longer. An app that is too old stays that until its update. */
    fun after(problem: SyncProblem, userId: String) = pause.update { last ->
        val before = last?.takeIf { it.userId == userId }?.length
        val length = when (problem) {
            // Nothing was asked of the server, or only the user can go on.
            SyncProblem.OFFLINE, SyncProblem.SIGNED_OUT, SyncProblem.PAUSED -> return@update last
            SyncProblem.APP_TOO_OLD -> LONGEST_REST
            SyncProblem.OTHER -> before?.let { minOf(it * 2, LONGEST_REST) } ?: FIRST_REST
        }
        Pause(userId, length, time.markNow() + length)
    }

    fun end() {
        pause.value = null
    }
}
