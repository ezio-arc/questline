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
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn

/**
 * One event on one day.
 *
 * @property asksForTask whether to offer to turn it into a task.
 */
@Immutable
data class MeetingState(
    val link: EventLink,
    val hours: EventHours,
    val title: String,
    val isOptional: Boolean = false,
    val asksForTask: Boolean = false,
    val repeats: Boolean = false
) {
    val date: LocalDate get() = hours.day
}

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

private fun EventItem.toMeetingState(date: LocalDate, zone: TimeZone) =
    MeetingState(link, EventHours(time, date, zone), shownTitle, optional, repeats = repeats)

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
