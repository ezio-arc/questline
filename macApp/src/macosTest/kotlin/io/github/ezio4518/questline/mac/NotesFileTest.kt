@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package io.github.ezio4518.questline.mac

import io.github.ezio4518.questline.core.analytics.UsageNotes
import io.github.ezio4518.questline.core.data.appFolder
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.notices.NoticeLog
import io.github.ezio4518.questline.core.notices.Snooze
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlin.uuid.Uuid
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.writeToFile

class NotesFileTest {
    private val now = Instant.parse("2026-12-28T10:00:00Z")
    private val name = "test-${Uuid.random()}.json"

    @Test
    fun allThatTheNoticesNeedOutlivesTheApp() = runTest {
        val log = NoticeLog(
            next = now,
            waiting = setOf("gym 2026-12-28 19:00"),
            said = setOf("event standup 1798452000"),
            snoozed = mapOf(
                TaskId("gym") to Snooze(now + 1.hours, LocalTime(9, 0)),
                TaskId("bank") to Snooze(now + 2.hours)
            ),
            lastSound = now - 1.hours,
            soundOf = "gym",
            sentOn = LocalDate(2026, 12, 28),
            sent = 3,
            panelSaid = now - 2.hours
        )
        assertEquals(NoticeLog(), NoticeLogOnMac(name).read())
        NoticeLogOnMac(name).write(log)
        assertEquals(log, NoticeLogOnMac(name).read())
    }

    @Test
    fun theNotesOfAnOlderVersionStillCount() = runTest {
        val old = """{"next":"$now","snoozed":{"gym":"$now"},"sent":2}"""
        NSString.create(string = old)
            .writeToFile("${appFolder()}/$name", atomically = true, NSUTF8StringEncoding, null)
        assertEquals(
            NoticeLog(next = now, snoozed = mapOf(TaskId("gym") to Snooze(now)), sent = 2),
            NoticeLogOnMac(name).read()
        )
    }

    @Test
    fun theNotesOfTheUsageOutliveTheApp() = runTest {
        val notes = UsageNotes(id = "random", flags = setOf("stop-sync"))
        UsageNotesOnMac(name).write(notes)
        assertEquals(notes, UsageNotesOnMac(name).read())
    }
}
