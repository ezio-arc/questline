package io.github.ezio4518.questline.core.data

import io.github.ezio4518.questline.core.model.DayState
import io.github.ezio4518.questline.core.model.PushEvent
import io.github.ezio4518.questline.core.model.Settings
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.rules.Command
import io.github.ezio4518.questline.core.rules.Effect
import io.github.ezio4518.questline.core.rules.RuleContext
import io.github.ezio4518.questline.core.rules.State
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.minus

/** The one way to the stored tasks. Screens don't use it directly, they go through [Quests]. */
interface TaskRepository {
    /**
     * What the rules and the screens need, again after every change. One transaction reads it, so a
     * half finished change never shows. Left out are the tasks that were closed before
     * [keepsClosedSince], the push history, which no rule needs to decide, and the settings, which
     * [Quests] adds.
     */
    val state: Flow<State>

    fun pushHistory(id: TaskId): Flow<List<PushEvent>>

    /**
     * Decides on [command] and saves all of its changes, or none of them. The reading is in the
     * same transaction, so the alarm and the app can't both do the rollover of one day.
     */
    suspend fun run(command: Command, settings: Settings, context: RuleContext): Decision

    /** Takes [decision] back, and nothing that came after it. */
    suspend fun undo(decision: Decision, at: Instant)

    /** Saves all of [changes] or none of them. */
    suspend fun save(changes: List<Effect.Change>, at: Instant)
}

/** For the time zones, which can put one instant on days that are two apart. */
private val MARGIN = DatePeriod(days = 2)

/** A task that was closed before this moment is not in [TaskRepository.state]. */
fun DayState.keepsClosedSince(): Instant =
    lastRolloverDate?.minus(MARGIN)?.atStartOfDayIn(TimeZone.UTC) ?: Instant.DISTANT_PAST

/** @property before the state that [effects] were decided on, which Undo needs. */
data class Decision(
    val command: Command,
    val before: State,
    val effects: List<Effect>,
    val today: LocalDate
)
