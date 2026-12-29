package io.github.ezio4518.questline.core.rules

import io.github.ezio4518.questline.core.model.CalendarSnapshot
import io.github.ezio4518.questline.core.model.EventItem
import io.github.ezio4518.questline.core.model.EventLink
import io.github.ezio4518.questline.core.model.EventTime
import io.github.ezio4518.questline.core.model.Settings
import io.github.ezio4518.questline.core.model.events
import kotlin.time.Duration
import kotlin.time.Instant
import kotlinx.datetime.toLocalDateTime

private const val SECONDS_PER_MINUTE = 60

/** One for each event that is still to come, but none for an event in the night. */
internal fun CalendarSnapshot.headsUps(
    settings: Settings,
    now: Now,
    thresholds: Thresholds
): List<Planned> = events.orEmpty().filter { it.isShown }
    .mapNotNull { it.headsUp(settings, now, thresholds.headsUpBefore) }

private fun EventItem.headsUp(settings: Settings, now: Now, before: Duration): Planned? {
    val time = (time as? EventTime.Timed)?.takeIf { it.start > now.instant } ?: return null
    val at = now.copy(instant = time.start - before).firstAwake(settings)
    // The alarm can be late, or the user just awake, and then less time is left.
    val left = minOf(before, time.start - now.instant).inWholeSeconds
    val notice = Notice.EventSoon(
        event = EventLink(id, time.start, time.end),
        title = title,
        startTime = time.start.toLocalDateTime(now.zone).time,
        minutes = ((left + SECONDS_PER_MINUTE - 1) / SECONDS_PER_MINUTE).toInt()
    )
    return Planned(at, notice, until = time.start).takeIf { at < time.start }
}

/** This moment, or the end of the night that it lies in. */
private fun Now.firstAwake(settings: Settings): Instant {
    if (!isNight(settings)) return instant
    val wake = instantAt(today, settings.wake)
    return if (wake > instant) wake else instantAt(tomorrow, settings.wake)
}

/**
 * The ones that are not over yet, as Lock in shows them. Zero also when nobody knows, because then
 * there is nothing to say about them.
 */
fun CalendarSnapshot.meetingsToday(now: Now): Int = eventsOn(events.orEmpty(), now.today, now)
    .count { event -> (event.time as? EventTime.Timed)?.let { it.end > now.instant } ?: false }
