package io.github.ezio4518.questline.feature.components

import androidx.compose.runtime.Immutable
import io.github.ezio4518.questline.core.model.CalendarSnapshot
import io.github.ezio4518.questline.core.model.EventItem
import io.github.ezio4518.questline.core.model.EventLink
import io.github.ezio4518.questline.core.model.EventTime
import io.github.ezio4518.questline.core.model.day
import io.github.ezio4518.questline.core.rules.Now
import io.github.ezio4518.questline.core.rules.eventsOn
import io.github.ezio4518.questline.core.rules.soundsLikeTask
import io.github.ezio4518.questline.core.words.CalendarTexts
import io.github.ezio4518.questline.core.words.eventTimeText
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime

/**
 * One event on one day.
 *
 * @property detail its time, and whether the user has to be there.
 * @property asksForTask whether to offer to turn it into a task.
 */
@Immutable
data class MeetingState(
    val link: EventLink,
    val date: LocalDate,
    val title: String,
    val detail: String,
    val isOptional: Boolean = false,
    val asksForTask: Boolean = false,
    val repeats: Boolean = false
)

/** What can be done with an event. The event itself stays as it is in the calendar. */
@Immutable
class MeetingActions(
    val onOpen: (EventLink) -> Unit = {},
    val onPrepare: (MeetingState) -> Unit = {},
    /** The answer to [MeetingState.asksForTask]. */
    val onAnswer: (MeetingState, isWanted: Boolean) -> Unit = { _, _ -> }
)

/** Null when it isn't known, because that must not look like a day without meetings. */
fun CalendarSnapshot.meetingsOn(date: LocalDate, now: Now): List<MeetingState>? =
    (this as? CalendarSnapshot.Connected)?.let { calendar ->
        // An invite to two accounts of the user is one meeting.
        eventsOn(calendar.events, date, now).groupBy { it.title to it.time }.values.map { same ->
            val asksForTask = same.all { it.soundsLikeTask() && it.link.day !in calendar.asked }
            same.first().toMeetingState(date, now.zone).copy(asksForTask = asksForTask)
        }
    }

val EventItem.shownTitle: String get() = title.ifBlank { CalendarTexts.NO_TITLE }

/** The part of the event that is on [date], and whether the user has to be there. */
fun EventItem.detailOn(date: LocalDate, zone: TimeZone): String {
    val times = when (val time = time) {
        is EventTime.Timed ->
            eventTimeText(time.start.toLocalDateTime(zone), time.end.toLocalDateTime(zone), date)

        is EventTime.AllDay -> CalendarTexts.ALL_DAY
    }
    return if (optional) "$times · ${CalendarTexts.OPTIONAL}" else times
}

private fun EventItem.toMeetingState(date: LocalDate, zone: TimeZone) =
    MeetingState(link, date, shownTitle, detailOn(date, zone), optional, repeats = repeats)

private val EventItem.link: EventLink
    get() = when (val time = time) {
        is EventTime.Timed -> EventLink(id, time.start, time.end)

        // Calendar apps count all-day events in UTC.
        is EventTime.AllDay -> EventLink(
            id,
            time.start.atStartOfDayIn(TimeZone.UTC),
            time.end.atStartOfDayIn(TimeZone.UTC)
        )
    }
