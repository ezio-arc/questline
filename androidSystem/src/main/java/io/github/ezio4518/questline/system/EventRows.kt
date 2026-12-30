package io.github.ezio4518.questline.system

import android.database.Cursor
import android.provider.CalendarContract.Attendees
import android.provider.CalendarContract.Instances
import io.github.ezio4518.questline.core.model.CalendarId
import io.github.ezio4518.questline.core.model.EventId
import io.github.ezio4518.questline.core.model.EventItem
import io.github.ezio4518.questline.core.model.EventResponse
import io.github.ezio4518.questline.core.model.EventTime
import io.github.ezio4518.questline.core.model.EventType
import kotlin.time.Instant
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime

internal val EVENT_COLUMNS = arrayOf(
    Instances.EVENT_ID,
    Instances.CALENDAR_ID,
    Instances.TITLE,
    Instances.BEGIN,
    Instances.END,
    Instances.ALL_DAY,
    Instances.STATUS,
    Instances.SELF_ATTENDEE_STATUS,
    Instances.AVAILABILITY,
    Instances.RRULE,
    Instances.RDATE
)

internal data class Guest(val eventId: String, val mail: String, val isOptional: Boolean) {
    companion object {
        val COLUMNS =
            arrayOf(Attendees.EVENT_ID, Attendees.ATTENDEE_EMAIL, Attendees.ATTENDEE_TYPE)
    }
}

internal fun Cursor.toGuest() = Guest(
    eventId = number(Attendees.EVENT_ID).toString(),
    mail = text(Attendees.ATTENDEE_EMAIL),
    isOptional = number(Attendees.ATTENDEE_TYPE) == Attendees.TYPE_OPTIONAL.toLong()
)

/** @param owner how the user, who is one of the [guests], is called among them. */
internal fun EventItem.with(guests: List<Guest>, owner: String): EventItem {
    val (user, others) = guests.partition { it.mail.equals(owner, ignoreCase = true) }
    return copy(optional = user.any { it.isOptional }, hasGuests = others.isNotEmpty())
}

/** Gives each event its own [guests]. The [owners] are those of the calendars. */
internal fun List<EventItem>.withGuests(
    guests: List<Guest>,
    owners: Map<CalendarId, String>
): List<EventItem> {
    val guestsOf = guests.groupBy { it.eventId }
    return map { it.with(guestsOf[it.id.value].orEmpty(), owners[it.calendarId].orEmpty()) }
}

/** One row of Android's events, with the numbers that Android uses. */
internal data class EventRow(
    val id: Long,
    val calendar: Long,
    val title: String,
    val begin: Instant,
    val end: Instant,
    val isAllDay: Boolean,
    val status: Int,
    val answer: Int,
    val availability: Int,
    val repeats: Boolean
)

internal fun Cursor.toEventRow() = EventRow(
    id = number(Instances.EVENT_ID),
    calendar = number(Instances.CALENDAR_ID),
    title = text(Instances.TITLE),
    begin = Instant.fromEpochMilliseconds(number(Instances.BEGIN)),
    end = Instant.fromEpochMilliseconds(number(Instances.END)),
    isAllDay = number(Instances.ALL_DAY) == 1L,
    status = number(Instances.STATUS).toInt(),
    answer = number(Instances.SELF_ATTENDEE_STATUS).toInt(),
    availability = number(Instances.AVAILABILITY).toInt(),
    repeats = listOf(Instances.RRULE, Instances.RDATE).any { text(it).isNotEmpty() }
)

/** Null for an event that was called off. */
internal fun EventRow.toEventItem(calendars: Map<Long, CalendarId>): EventItem? {
    val calendarId = calendars[calendar].takeIf { status != Instances.STATUS_CANCELED }
    return calendarId?.let {
        EventItem(
            id = EventId(id.toString()),
            calendarId = it,
            title = title.trim(),
            time = eventTime(begin, end, isAllDay),
            // Android's store doesn't say what kind of event it is.
            type = EventType.DEFAULT,
            response = eventResponse(answer),
            takesTime = availability != Instances.AVAILABILITY_FREE,
            repeats = repeats
        )
    }
}

/** An all-day event is stored from midnight to midnight in UTC, wherever the phone is. */
internal fun eventTime(begin: Instant, end: Instant, isAllDay: Boolean): EventTime {
    if (!isAllDay) return EventTime.Timed(begin, maxOf(begin, end))
    val first = begin.toLocalDateTime(TimeZone.UTC).date
    val last = end.toLocalDateTime(TimeZone.UTC).date
    return EventTime.AllDay(first, maxOf(last, first.plus(1, DateTimeUnit.DAY)))
}

/** An event without guests has no answer, and it is the user's own. */
internal fun eventResponse(status: Int): EventResponse = when (status) {
    Attendees.ATTENDEE_STATUS_DECLINED -> EventResponse.DECLINED
    Attendees.ATTENDEE_STATUS_INVITED -> EventResponse.NEEDS_ACTION
    Attendees.ATTENDEE_STATUS_TENTATIVE -> EventResponse.TENTATIVE
    else -> EventResponse.ACCEPTED
}

internal fun Cursor.text(column: String): String =
    getString(getColumnIndexOrThrow(column)).orEmpty()

internal fun Cursor.number(column: String): Long = getLong(getColumnIndexOrThrow(column))
