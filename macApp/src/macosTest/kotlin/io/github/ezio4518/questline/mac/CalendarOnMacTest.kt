package io.github.ezio4518.questline.mac

import io.github.ezio4518.questline.core.model.EventTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

class CalendarOnMacTest {
    private val zone = TimeZone.of("Asia/Kolkata")

    private fun allDay(start: String, end: String) =
        eventTime(Instant.parse(start), Instant.parse(end), isAllDay = true, zone)

    @Test
    fun aWholeDayIsTheDayWhereTheUserIs() {
        val day = EventTime.AllDay(LocalDate(2026, 12, 28), LocalDate(2026, 12, 29))

        assertEquals(day, allDay("2026-12-27T18:30:00Z", "2026-12-28T18:29:59Z"))
        assertEquals(day, allDay("2026-12-27T18:30:00Z", "2026-12-28T18:30:00Z"))
        assertEquals(day, allDay("2026-12-27T18:30:00Z", "2026-12-27T18:30:00Z"))
    }

    @Test
    fun severalDaysEndAfterTheLastOne() = assertEquals(
        EventTime.AllDay(LocalDate(2026, 12, 28), LocalDate(2026, 12, 31)),
        allDay("2026-12-27T18:30:00Z", "2026-12-30T18:29:59Z")
    )

    @Test
    fun theCalendarWithTheAddressIsTheMainOneOfGoogle() {
        assertTrue(isMain("me@example.com", "Google", isEditable = true))
        assertTrue(isMain("me@example.com", "me@example.com", isEditable = true))
        assertFalse(isMain("colleague@example.com", "Google", isEditable = false))
        assertFalse(isMain("Family", "Google", isEditable = true))
    }

    @Test
    fun aRepeatingEventIsOpenedOnItsDay() {
        val start = Instant.parse("2026-12-28T09:30:00Z")

        assertEquals("ical://ekevent/A?method=show&options=more", eventAddress("A", start, false))
        assertEquals(
            "ical://ekevent/20261228T093000Z/A?method=show&options=more",
            eventAddress("A", start, true)
        )
    }
}
