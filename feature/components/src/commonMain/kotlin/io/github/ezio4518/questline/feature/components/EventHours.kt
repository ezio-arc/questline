package io.github.ezio4518.questline.feature.components

import androidx.compose.runtime.Immutable
import io.github.ezio4518.questline.core.model.EventTime
import io.github.ezio4518.questline.core.words.CalendarTexts
import io.github.ezio4518.questline.core.words.ClockStyle
import io.github.ezio4518.questline.core.words.eventTimeText
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** When an event is, as [day] sees it. */
@Immutable
data class EventHours(val time: EventTime, val day: LocalDate, val zone: TimeZone) {
    /** The part of the event that is on [day], and whether the user has to be there. */
    internal fun text(isOptional: Boolean, clock: ClockStyle): String {
        val times = when (time) {
            is EventTime.Timed -> eventTimeText(
                time.start.toLocalDateTime(zone),
                time.end.toLocalDateTime(zone),
                day,
                clock
            )

            is EventTime.AllDay -> CalendarTexts.ALL_DAY
        }
        return if (isOptional) "$times · ${CalendarTexts.OPTIONAL}" else times
    }
}
