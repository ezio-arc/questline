package io.github.ezio4518.questline.feature.today

import androidx.compose.runtime.Immutable
import io.github.ezio4518.questline.core.model.Area
import io.github.ezio4518.questline.core.model.CalendarProblem
import io.github.ezio4518.questline.core.model.CalendarSnapshot
import io.github.ezio4518.questline.core.model.EventItem
import io.github.ezio4518.questline.core.model.EventLink
import io.github.ezio4518.questline.core.model.EventTime
import io.github.ezio4518.questline.core.model.Ritual
import io.github.ezio4518.questline.core.model.Tier
import io.github.ezio4518.questline.core.model.problem
import io.github.ezio4518.questline.core.rules.AppDay
import io.github.ezio4518.questline.core.rules.Now
import io.github.ezio4518.questline.core.rules.State
import io.github.ezio4518.questline.core.rules.allDayEvents
import io.github.ezio4518.questline.core.rules.dayRecord
import io.github.ezio4518.questline.core.rules.doneToday
import io.github.ezio4518.questline.core.rules.freeTime
import io.github.ezio4518.questline.core.rules.mainQuestIsStacked
import io.github.ezio4518.questline.core.rules.meetingsToday
import io.github.ezio4518.questline.core.rules.openToday
import io.github.ezio4518.questline.core.rules.openTomorrow
import io.github.ezio4518.questline.core.rules.ritualFor
import io.github.ezio4518.questline.core.rules.streak
import io.github.ezio4518.questline.core.rules.upNext
import io.github.ezio4518.questline.core.rules.visibleStreak
import io.github.ezio4518.questline.feature.components.EventHours
import io.github.ezio4518.questline.feature.components.Section
import io.github.ezio4518.questline.feature.components.TaskRowState
import io.github.ezio4518.questline.feature.components.UpNextState
import io.github.ezio4518.questline.feature.components.shownTitle
import io.github.ezio4518.questline.feature.components.toRowState
import kotlin.time.Duration
import kotlinx.datetime.LocalDate

/**
 * Everything the Today screen shows, worked out already. The screen only draws it.
 *
 * @property streak null while it is too short to show.
 * @property calendarProblem why the calendar can't be shown, or null.
 * @property freeTime null without a calendar.
 * @property stackedCap the user's cap when the first tier holds more tasks than that.
 * @property ritual the one that Today offers now, or null.
 * @property meetings how many are still to come today, or zero when nobody knows.
 * @property tomorrow what is planned for the next day already.
 * @property isSwept true once every task of the first tier is done.
 */
@Immutable
data class TodayState(
    val day: AppDay,
    val name: String?,
    val streak: Int?,
    val allDay: List<String>,
    val calendarProblem: CalendarProblem?,
    val upNext: UpNextState?,
    val freeTime: Duration?,
    val mainDone: Int,
    val mainTotal: Int,
    val stackedCap: Int?,
    val tiers: List<Section<Tier>>,
    val done: List<TaskRowState>,
    val ritual: Ritual? = null,
    val meetings: Int = 0,
    val tomorrow: List<TaskRowState> = emptyList()
) {
    val date: LocalDate get() = day.date

    val isSwept: Boolean get() = mainTotal > 0 && mainDone == mainTotal

    /** The same day with the tasks of [area] alone, or with all of them for null. */
    fun only(area: Area?): TodayState {
        if (area == null) return this
        fun List<TaskRowState>.ofArea() = filter { it.area == area }
        return copy(
            tiers = tiers.map { Section(it.key, it.tasks.ofArea()) },
            done = done.ofArea(),
            tomorrow = tomorrow.ofArea()
        )
    }

    val isEmpty: Boolean get() = done.isEmpty() && tiers.all { it.tasks.isEmpty() }
}

/** Turns the stored data into what the screen shows. */
fun todayState(state: State, calendar: CalendarSnapshot, now: Now, name: String?): TodayState {
    val today = now.today
    val record = state.dayRecord(today, now)
    val events = (calendar as? CalendarSnapshot.Connected)?.events
    val isStacked = mainQuestIsStacked(state.tasks, today, state.settings)
    return TodayState(
        day = now.day,
        name = name,
        streak = visibleStreak(streak(state.records, record)),
        allDay = allDayEvents(events.orEmpty(), today).map { it.shownTitle }.distinct(),
        calendarProblem = calendar.problem,
        upNext = upNext(events.orEmpty(), now.instant)?.toUpNextState(now),
        freeTime = freeTime(events, today, state.settings, now.zone),
        mainDone = record.mainDone,
        mainTotal = record.mainTotal,
        stackedCap = state.settings.mainQuestCap.takeIf { isStacked },
        tiers = Tier.entries.map { tier ->
            Section(tier, state.tasks.openToday(tier, today).map { it.toRowState(today) })
        },
        done = state.tasks.doneToday(now).map { it.toRowState(today) },
        ritual = ritualFor(state, now),
        meetings = calendar.meetingsToday(now),
        tomorrow = state.tasks.openTomorrow(now).map { it.toRowState(today) }
    )
}

private fun EventItem.toUpNextState(now: Now): UpNextState? = (time as? EventTime.Timed)?.let {
    UpNextState(
        link = EventLink(id, it.start, it.end),
        hours = EventHours(it, now.today, now.zone),
        title = shownTitle,
        untilStart = it.start - now.instant,
        isOptional = optional
    )
}
