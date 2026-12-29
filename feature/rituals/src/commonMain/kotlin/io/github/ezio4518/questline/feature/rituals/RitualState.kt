package io.github.ezio4518.questline.feature.rituals

import androidx.compose.runtime.Immutable
import io.github.ezio4518.questline.core.data.Snapshot
import io.github.ezio4518.questline.core.model.CalendarProblem
import io.github.ezio4518.questline.core.model.CalendarSnapshot
import io.github.ezio4518.questline.core.model.EventTime
import io.github.ezio4518.questline.core.model.Task
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.model.Tier
import io.github.ezio4518.questline.core.model.events
import io.github.ezio4518.questline.core.model.problem
import io.github.ezio4518.questline.core.rules.AppDay
import io.github.ezio4518.questline.core.rules.carriedOver
import io.github.ezio4518.questline.core.rules.doneToday
import io.github.ezio4518.questline.core.rules.freeTime
import io.github.ezio4518.questline.core.rules.mainQuestIsStacked
import io.github.ezio4518.questline.core.rules.openToday
import io.github.ezio4518.questline.core.rules.openTomorrow
import io.github.ezio4518.questline.core.rules.pushLeadsToMain
import io.github.ezio4518.questline.core.rules.unfinishedToday
import io.github.ezio4518.questline.feature.components.MeetingState
import io.github.ezio4518.questline.feature.components.Section
import io.github.ezio4518.questline.feature.components.TaskRowState
import io.github.ezio4518.questline.feature.components.meetingsOn
import io.github.ezio4518.questline.feature.components.toRowState
import kotlin.time.Duration
import kotlin.time.Instant
import kotlinx.datetime.LocalDate

/**
 * The morning.
 *
 * @property carried what is left to decide on. These tasks are not in [tiers] yet.
 * @property plannedMin the estimates of all tasks in [tiers] and [carried] together.
 * @property meetings the ones that are not over yet, or null when they aren't known.
 * @property free null without a calendar.
 * @property stackedCap the user's cap when the first tier holds more tasks than that.
 */
@Immutable
data class LockInState(
    val day: AppDay,
    val carried: List<TaskRowState>,
    val tiers: List<Section<Tier>>,
    val plannedMin: Int,
    val meetings: List<MeetingState>? = null,
    val calendarProblem: CalendarProblem? = null,
    val free: Duration? = null,
    val stackedCap: Int? = null
)

/**
 * The evening.
 *
 * @property onTheWayToMain the open ones that a push makes a Main Quest anyway, or leaves one.
 */
@Immutable
data class WrapUpState(
    val date: LocalDate,
    val done: List<TaskRowState>,
    val open: List<TaskRowState>,
    val tomorrow: List<TaskRowState>,
    val onTheWayToMain: Set<TaskId> = emptySet()
)

/** @param kept the tasks that the user decided to keep a moment ago. */
internal fun lockInState(
    snapshot: Snapshot,
    kept: Set<TaskId>,
    calendar: CalendarSnapshot
): LockInState {
    val (state, now) = snapshot
    val today = now.today
    val tasks = state.tasks
    val carried = tasks.carriedOver(today).filterNot { it.id in kept }
    return LockInState(
        day = now.day,
        carried = carried.toRows(today),
        tiers = listOf(Tier.MAIN, Tier.SIDE).map { tier ->
            Section(tier, (tasks.openToday(tier, today) - carried.toSet()).toRows(today))
        },
        plannedMin = tasks.unfinishedToday(today).sumOf { it.estimateMin ?: 0 },
        meetings = calendar.withoutEnded(now.instant).meetingsOn(today, now),
        calendarProblem = calendar.problem,
        free = freeTime(calendar.events, today, state.settings, now.zone),
        stackedCap = state.settings.mainQuestCap
            .takeIf { mainQuestIsStacked(tasks, today, state.settings) }
    )
}

/** An all-day event lasts as long as its day. */
private fun CalendarSnapshot.withoutEnded(now: Instant): CalendarSnapshot = when (this) {
    is CalendarSnapshot.Connected ->
        copy(
            events = events.filterNot {
                (it.time as? EventTime.Timed)?.run { end <= now } == true
            }
        )

    else -> this
}

internal fun wrapUpState(snapshot: Snapshot): WrapUpState {
    val now = snapshot.now
    val tasks = snapshot.state.tasks
    val open = tasks.unfinishedToday(now.today)
    return WrapUpState(
        date = now.today,
        done = tasks.doneToday(now).toRows(now.today),
        open = open.toRows(now.today),
        tomorrow = tasks.openTomorrow(now).toRows(now.today),
        onTheWayToMain = open.filter { pushLeadsToMain(it, snapshot.state) }.map { it.id }.toSet()
    )
}

private fun List<Task>.toRows(today: LocalDate) = map { it.toRowState(today) }
