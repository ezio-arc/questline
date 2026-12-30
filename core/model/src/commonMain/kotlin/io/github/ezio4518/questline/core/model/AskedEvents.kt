package io.github.ezio4518.questline.core.model

import kotlin.time.Instant

/** One day of [event]. Only for a repeating one there are others. */
data class EventDay(val event: EventId, val start: Instant)

val EventLink.day: EventDay get() = EventDay(id, start)

/**
 * The events that the user was asked to turn into a task. Nobody is asked twice, except about a day
 * of a repeating event that was changed by itself, which is an event of its own.
 *
 * @property events with all their days.
 * @property days the only ones of their event that nobody asks about again.
 */
data class AskedEvents(
    val events: Set<EventId> = emptySet(),
    val days: Set<EventDay> = emptySet()
) {
    operator fun contains(day: EventDay): Boolean = day.event in events || day in days

    /** @param asksNextTime whether the question comes again for the next day of the event. */
    fun with(day: EventDay, asksNextTime: Boolean): AskedEvents =
        if (asksNextTime) copy(days = days + day) else copy(events = events + day.event)

    /** Takes one answer back. */
    fun without(day: EventDay): AskedEvents =
        if (day in days) copy(days = days - day) else copy(events = events - day.event)
}
