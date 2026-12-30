package io.github.ezio4518.questline.system

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class CalendarRowTest {
    private val google = CalendarRow(
        id = 1,
        name = "Work",
        account = "me@mail.com",
        accountType = "com.google",
        owner = "team@group.calendar.google.com",
        isPrimary = false
    )

    @Test
    fun theChoiceOfAGoogleCalendarOutlivesANewName() {
        val id = google.calendarId
        assertEquals("me@mail.com/team@group.calendar.google.com", id.value)
        assertEquals(id, google.copy(id = 2, name = "Team").calendarId)
    }

    @Test
    fun theCalendarsOfOneExchangeAccountAreDifferentOnes() {
        val main = google.copy(accountType = "com.android.exchange", owner = "me@mail.com")
        assertNotEquals(main.calendarId, main.copy(name = "Birthdays").calendarId)
        assertNotEquals(main.calendarId, main.copy(accountType = "com.other").calendarId)
    }

    @Test
    fun aCalendarWithoutANameHasTheOneOfItsAccount() {
        assertEquals("me@mail.com", google.copy(name = " ").toInfo().name)
    }
}
