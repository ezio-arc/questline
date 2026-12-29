package io.github.ezio4518.questline.core.rules

import io.github.ezio4518.questline.core.model.EventItem
import io.github.ezio4518.questline.core.model.EventTime
import kotlin.time.Instant
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

/**
 * What the calendar has on [date]: the all-day events, and then the others by their start. [date]
 * is the app's day, so an event soon after midnight is on the evening before it.
 */
fun eventsOn(events: List<EventItem>, date: LocalDate, now: Now): List<EventItem> {
    val start = now.dayStart(date)
    val end = now.dayStart(date.plus(1, DateTimeUnit.DAY))
    val timed = events.mapNotNull { event -> (event.time as? EventTime.Timed)?.let { event to it } }
        .filter { (event, time) -> event.isShown && time.touches(start, end) }
        .sortedBy { (_, time) -> time.start }
        .map { (event, _) -> event }
    return allDayEvents(events, date) + timed
}

private fun EventTime.Timed.touches(from: Instant, to: Instant) =
    start < to && (start >= from || end > from)
