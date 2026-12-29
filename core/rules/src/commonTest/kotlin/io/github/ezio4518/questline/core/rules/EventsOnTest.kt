package io.github.ezio4518.questline.core.rules

import io.github.ezio4518.questline.core.model.CalendarId
import io.github.ezio4518.questline.core.model.CalendarSnapshot
import io.github.ezio4518.questline.core.model.EventId
import io.github.ezio4518.questline.core.model.EventItem
import io.github.ezio4518.questline.core.model.EventResponse
import io.github.ezio4518.questline.core.model.EventTime
import io.github.ezio4518.questline.core.model.EventType
import io.github.ezio4518.questline.core.model.Settings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.atTime
import kotlinx.datetime.toInstant

class EventsOnTest {
    private val now = context().now

    private val EventItem.start get() = (time as EventTime.Timed).start

    private fun event(id: String, time: EventTime) = EventItem(
        id = EventId(id),
        calendarId = CalendarId("me"),
        title = id,
        time = time,
        type = EventType.DEFAULT,
        response = EventResponse.ACCEPTED
    )

    private fun timed(
        id: String,
        date: LocalDate,
        time: String,
        lasts: Duration = 1.hours
    ): EventItem {
        val start = date.atTime(LocalTime.parse(time)).toInstant(KOLKATA)
        return event(id, EventTime.Timed(start, start + lasts))
    }

    @Test
    fun aDayGoesFromBoundaryToBoundary() {
        val events = listOf(
            timed("lunch", TODAY, "13:00"),
            timed("party", day(1), "01:00"),
            timed("train", TODAY, "02:00", lasts = 3.hours),
            timed("over", TODAY, "02:00"),
            timed("tomorrow", day(1), "04:00"),
            event("trip", EventTime.AllDay(TODAY, day(1)))
        )

        assertEquals(
            listOf("trip", "train", "lunch", "party"),
            eventsOn(events, TODAY, now).map { it.title }
        )
    }

    @Test
    fun declinedEventsAreLeftOutAndMomentsStay() {
        val events = listOf(
            timed("declined", TODAY, "13:00").copy(response = EventResponse.DECLINED),
            timed("moment", TODAY, "04:00", lasts = Duration.ZERO),
            timed("midnight", TODAY, "00:00", lasts = 4.hours)
        )

        assertEquals(listOf("moment"), eventsOn(events, TODAY, now).map { it.title })
    }

    @Test
    fun lockInCountsWhatIsNotOver() {
        val events = listOf(
            timed("over", TODAY, "08:00"),
            timed("running", TODAY, "09:30"),
            timed("later", TODAY, "14:00"),
            event("trip", EventTime.AllDay(TODAY, day(1)))
        )

        assertEquals(2, CalendarSnapshot.Connected(events).meetingsToday(now))
    }

    @Test
    fun aMeetingRightAfterWakingUpIsSaidThen() {
        val early = now.copy(instant = TODAY.atTime(LocalTime(5, 0)).toInstant(KOLKATA))
        val standup = timed("Standup", day(0), "07:05")
        val flight = timed("Flight", day(0), "06:00")
        val planned = CalendarSnapshot.Connected(listOf(standup, flight))
            .headsUps(Settings(), early, Thresholds())

        assertEquals(listOf(standup.start - 5.minutes), planned.map { it.at })
    }
}
