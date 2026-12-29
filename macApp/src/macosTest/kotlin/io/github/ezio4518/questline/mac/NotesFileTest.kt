package io.github.ezio4518.questline.mac

import io.github.ezio4518.questline.core.analytics.UsageNotes
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.notices.NoticeLog
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlin.uuid.Uuid
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate

class NotesFileTest {
    private val now = Instant.parse("2026-12-28T10:00:00Z")
    private val name = "test-${Uuid.random()}.json"

    @Test
    fun allThatTheNoticesNeedOutlivesTheApp() = runTest {
        val log = NoticeLog(
            next = now,
            snoozed = mapOf(TaskId("gym") to now + 1.hours),
            lastSound = now - 1.hours,
            sentOn = LocalDate(2026, 12, 28),
            sent = 3,
            panelSaid = now - 2.hours
        )
        assertEquals(NoticeLog(), NoticeLogOnMac(name).read())
        NoticeLogOnMac(name).write(log)
        assertEquals(log, NoticeLogOnMac(name).read())
    }

    @Test
    fun theNotesOfTheUsageOutliveTheApp() = runTest {
        val notes = UsageNotes(id = "random", flags = setOf("stop-sync"))
        UsageNotesOnMac(name).write(notes)
        assertEquals(notes, UsageNotesOnMac(name).read())
    }
}
