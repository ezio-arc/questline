package io.github.ezio4518.questline.feature.upcoming

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.ezio4518.questline.core.data.Quests
import io.github.ezio4518.questline.core.model.CalendarProblem
import io.github.ezio4518.questline.core.model.CalendarSnapshot
import io.github.ezio4518.questline.core.model.EventId
import io.github.ezio4518.questline.core.model.problem
import io.github.ezio4518.questline.core.rules.Now
import io.github.ezio4518.questline.core.rules.UPCOMING_DAYS
import io.github.ezio4518.questline.core.rules.upcoming
import io.github.ezio4518.questline.feature.components.MeetingState
import io.github.ezio4518.questline.feature.components.Section
import io.github.ezio4518.questline.feature.components.asScreenState
import io.github.ezio4518.questline.feature.components.meetingsOn
import io.github.ezio4518.questline.feature.components.toRowState
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

/**
 * @property meetings without the days whose meetings aren't known.
 * @property lastRead the last day whose meetings are known, or null without a calendar.
 */
@Immutable
data class UpcomingState(
    val today: LocalDate,
    val days: List<Section<LocalDate>>,
    val meetings: Map<LocalDate, List<MeetingState>> = emptyMap(),
    val calendarProblem: CalendarProblem? = null,
    val lastRead: LocalDate? = null
)

class UpcomingViewModel(
    quests: Quests,
    calendar: Flow<CalendarSnapshot>,
    worker: CoroutineDispatcher = Dispatchers.Default
) : ViewModel() {
    val state: StateFlow<UpcomingState?> =
        combine(quests.snapshots, calendar) { (state, now), calendar ->
            val days = state.tasks.upcoming(now.today).map { (date, tasks) ->
                Section(date, tasks.map { it.toRowState(now.today) })
            }
            val lastRead = now.today.plus(UPCOMING_DAYS, DateTimeUnit.DAY)
                .takeIf { calendar is CalendarSnapshot.Connected }
            val meetings = days.map { it.key }
                .mapNotNull { date ->
                    calendar.knownOn(date, lastRead, now)?.let { date to it }
                }
                .toMap()
            UpcomingState(now.today, days, meetings.askOnce(), calendar.problem, lastRead)
        }
            .asScreenState(viewModelScope, worker)
}

/** Null when they aren't known. Without a calendar there are none to know of. */
private fun CalendarSnapshot.knownOn(date: LocalDate, lastRead: LocalDate?, now: Now) = when {
    this is CalendarSnapshot.Off -> emptyList()
    lastRead == null || date > lastRead -> null
    else -> meetingsOn(date, now)
}

/** A repeating event is there on many days, and the question stands only at the first of them. */
private fun Map<LocalDate, List<MeetingState>>.askOnce(): Map<LocalDate, List<MeetingState>> {
    val asked = mutableSetOf<EventId>()
    return mapValues { (_, meetings) ->
        meetings.map { it.copy(asksForTask = it.asksForTask && asked.add(it.link.id)) }
    }
}
