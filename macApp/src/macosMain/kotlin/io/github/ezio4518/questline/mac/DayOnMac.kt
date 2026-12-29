package io.github.ezio4518.questline.mac

import io.github.ezio4518.questline.core.data.CommandResult
import io.github.ezio4518.questline.core.data.Quests
import io.github.ezio4518.questline.core.rules.Command
import io.github.ezio4518.questline.core.sync.SyncOutcome
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.LocalDate

/** So soon after a sync, nobody has to wait for another one. */
private val FRESH = 1.minutes

/**
 * Brings what other devices did before a new day moves tasks on, and says when the user is here.
 * The app runs all the time, so that it runs says nothing about the user.
 *
 * @param sync gives up by itself when it takes too long.
 */
internal class DayOnMac(
    private val quests: Quests,
    private val clock: Clock = Clock.System,
    private val sync: suspend () -> SyncOutcome?
) {
    private val oneAtATime = Mutex()
    private var syncedAt: Instant? = null
    private var seen: LocalDate? = null

    /** To be called before the clock opens the day. */
    suspend fun prepare() = oneAtATime.withLock {
        val (state, now) = quests.snapshots.first()
        val opened = state.day.lastRolloverDate
        if (opened == null || opened < now.today) bringChanges()
    }

    /** The user looks at the list or uses it. Only the first time on each day does something. */
    suspend fun look() = oneAtATime.withLock {
        val today = quests.today()
        if (today == seen) return@withLock
        bringChanges()
        // When it fails, the next look tries again.
        if (quests.send(Command.OpenApp) is CommandResult.Saved) seen = today
    }

    private suspend fun bringChanges() {
        val isFresh = syncedAt?.let { clock.now() - it in Duration.ZERO..<FRESH } ?: false
        if (!isFresh && sync() is SyncOutcome.Done) syncedAt = clock.now()
    }
}
