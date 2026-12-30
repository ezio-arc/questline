package io.github.ezio4518.questline.core.rules

import io.github.ezio4518.questline.core.model.EventItem
import io.github.ezio4518.questline.core.model.EventResponse
import io.github.ezio4518.questline.core.model.EventTime
import io.github.ezio4518.questline.core.model.EventType
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.datetime.LocalDate

private val LOOK_AHEAD = 12.hours
private val SOON = 1.hours

/**
 * The event that the user needs to know of now: the one that runs, or else the next one within 12
 * hours. A long block doesn't hide what starts during it, so that takes over an hour ahead. An
 * event marked as free never hides a busy one.
 */
fun upNext(events: List<EventItem>, now: Instant): EventItem? {
    val near = events.filter { it.isShown }
        .mapNotNull { event -> (event.time as? EventTime.Timed)?.let { event to it } }
        .filter { (_, time) -> time.end > now && time.start <= now + LOOK_AHEAD }
    val (busy, free) = near.partition { (event, _) -> event.takesTime }
    val (running, coming) = busy.ifEmpty { free }.partition { (_, time) -> time.start <= now }
    val next = coming.minByOrNull { (_, time) -> time.start }
    val latest = running.maxByOrNull { (_, time) -> time.start }
    val takesOver = latest == null ||
        (next != null && next.second.start < minOf(latest.second.end, now + SOON))
    return (if (takesOver) next else latest)?.first
}

/** The all-day events of [date], such as a birthday or a holiday. */
fun allDayEvents(events: List<EventItem>, date: LocalDate): List<EventItem> =
    events.filter { event ->
        val time = event.time as? EventTime.AllDay
        event.isShown && time != null && date in time.start..<time.end
    }

/** Neither declined nor only a place to work at. */
internal val EventItem.isShown: Boolean
    get() = response != EventResponse.DECLINED && type != EventType.WORKING_LOCATION
