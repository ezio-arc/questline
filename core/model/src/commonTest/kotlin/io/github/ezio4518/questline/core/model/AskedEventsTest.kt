package io.github.ezio4518.questline.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

class AskedEventsTest {
    private val monday = EventDay(EventId("rent"), Instant.parse("2026-12-28T09:00:00Z"))
    private val nextMonday = monday.copy(start = monday.start + 7.days)
    private val other = monday.copy(event = EventId("gym"))

    @Test
    fun oneDayIsAskedAboutOnceAndTheNextOneAgain() {
        val asked = AskedEvents().with(monday, asksNextTime = true)
        assertTrue(monday in asked)
        assertFalse(nextMonday in asked)
        assertFalse(other in asked)
    }

    @Test
    fun withoutANextTimeEveryDayIsQuiet() {
        val asked = AskedEvents().with(monday, asksNextTime = false)
        assertTrue(monday in asked)
        assertTrue(nextMonday in asked)
        assertFalse(other in asked)
    }

    @Test
    fun takingAnAnswerBackLeavesTheOthers() {
        val quiet = AskedEvents().with(monday, asksNextTime = false)
        assertEquals(AskedEvents(), quiet.without(nextMonday))

        val both = AskedEvents().with(monday, asksNextTime = true).with(nextMonday, false)
        assertEquals(quiet, both.without(monday))
    }
}
