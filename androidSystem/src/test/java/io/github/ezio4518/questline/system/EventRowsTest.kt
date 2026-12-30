package io.github.ezio4518.questline.system

import android.provider.CalendarContract.Attendees
import android.provider.CalendarContract.Instances
import io.github.ezio4518.questline.core.model.CalendarId
import io.github.ezio4518.questline.core.model.EventId
import io.github.ezio4518.questline.core.model.EventResponse
import io.github.ezio4518.questline.core.model.EventTime
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EventRowsTest {
    private val christmas = LocalDate(2026, 12, 25)

    @Test
    fun anAllDayEventKeepsItsDateInEveryTimeZone() {
        val begin = Instant.parse("2026-12-25T00:00:00Z")
        val end = Instant.parse("2026-12-26T00:00:00Z")
        val expected = EventTime.AllDay(christmas, LocalDate(2026, 12, 26))
        assertEquals(expected, eventTime(begin, end, isAllDay = true))
    }

    @Test
    fun anAllDayEventWithoutAnEndLastsOneDay() {
        val begin = Instant.parse("2026-12-25T00:00:00Z")
        val expected = EventTime.AllDay(christmas, LocalDate(2026, 12, 26))
        assertEquals(expected, eventTime(begin, begin, isAllDay = true))
    }

    @Test
    fun anEventNeverEndsBeforeItStarts() {
        val begin = Instant.parse("2026-12-25T10:00:00Z")
        val end = Instant.parse("2026-12-25T09:00:00Z")
        assertEquals(EventTime.Timed(begin, begin), eventTime(begin, end, isAllDay = false))
    }

    private val mine = CalendarId("mine")
    private val row = EventRow(
        id = 7,
        calendar = 1,
        title = " All hands ",
        begin = Instant.parse("2026-12-25T10:00:00Z"),
        end = Instant.parse("2026-12-25T11:00:00Z"),
        isAllDay = false,
        status = Instances.STATUS_CONFIRMED,
        answer = Attendees.ATTENDEE_STATUS_ACCEPTED,
        availability = Instances.AVAILABILITY_BUSY,
        repeats = true
    )

    private fun EventRow.toItem() = toEventItem(mapOf(1L to mine))

    @Test
    fun aRowBecomesAnEvent() {
        val event = row.toItem()!!
        assertEquals(EventId("7"), event.id)
        assertTrue(event.repeats)
        assertEquals(mine, event.calendarId)
        assertEquals("All hands", event.title)
        assertEquals(EventTime.Timed(row.begin, row.end), event.time)
        assertTrue(event.takesTime)
        assertFalse(row.copy(availability = Instances.AVAILABILITY_FREE).toItem()!!.takesTime)
    }

    @Test
    fun whatIsCalledOffOrInAnotherCalendarIsNoEvent() {
        assertNull(row.copy(status = Instances.STATUS_CANCELED).toItem())
        assertNull(row.copy(calendar = 2).toItem())
    }

    @Test
    fun theAnswerIsTheOneThatTheUserGave() {
        val answers = mapOf(
            Attendees.ATTENDEE_STATUS_ACCEPTED to EventResponse.ACCEPTED,
            Attendees.ATTENDEE_STATUS_DECLINED to EventResponse.DECLINED,
            Attendees.ATTENDEE_STATUS_INVITED to EventResponse.NEEDS_ACTION,
            Attendees.ATTENDEE_STATUS_TENTATIVE to EventResponse.TENTATIVE,
            Attendees.ATTENDEE_STATUS_NONE to EventResponse.ACCEPTED
        )
        assertEquals(answers, answers.mapValues { row.copy(answer = it.key).toItem()?.response })
    }

    @Test
    fun onlyTheUsersOwnAnswerMakesAnEventOptional() {
        val event = row.toItem()!!
        val user = Guest("7", "Me@mail.com", isOptional = false)
        val asha = Guest("7", "asha@mail.com", isOptional = true)
        fun with(vararg guests: Guest) = event.with(guests.toList(), owner = "me@mail.com")

        assertFalse(with(user, asha).optional)
        assertTrue(with(user.copy(isOptional = true)).optional)
        assertTrue(with(user, asha).hasGuests)
        assertFalse(with(user).hasGuests)
    }

    @Test
    fun theGuestsOfAnotherEventDoNotCount() {
        val events = listOfNotNull(row.toItem(), row.copy(id = 8).toItem())
        val guests = listOf(Guest("8", "me@mail.com", isOptional = true))

        assertEquals(
            listOf(false, true),
            events.withGuests(guests, mapOf(mine to "me@mail.com")).map { it.optional }
        )
    }
}
