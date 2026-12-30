package io.github.ezio4518.questline.core.data

import io.github.ezio4518.questline.core.model.DayRecord
import io.github.ezio4518.questline.core.model.NoticeKind
import io.github.ezio4518.questline.core.model.Task
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.model.TaskStatus
import io.github.ezio4518.questline.core.model.ThemeMode
import io.github.ezio4518.questline.core.model.Tier
import io.github.ezio4518.questline.core.model.WordingMode
import io.github.ezio4518.questline.core.rules.Command
import io.github.ezio4518.questline.core.rules.NewTask
import io.github.ezio4518.questline.core.rules.Occurrences
import io.github.ezio4518.questline.core.rules.TaskDetails
import io.github.ezio4518.questline.core.sync.RowKey
import io.github.ezio4518.questline.core.sync.SyncOutcome
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.plus
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Two phones change the same things before they hear of each other. */
internal class SyncConflictsTest : SyncedPhones() {
    private suspend fun Phone.addDaily(title: String): TaskId {
        send(Command.Add(NewTask(TaskDetails(title, repeatRule = everyDay), DAY)))
        return tasks().single { it.title == title }.id
    }

    private suspend fun Phone.open(): List<Task> = tasks().filter { it.status == TaskStatus.Open }

    /** The one of a phone that comes late to it is no decision, whatever else happened on it. */
    @Test
    fun aRolloverWithAnEditNeverWinsOverADayThatTheUserPicked() = runTest {
        for (lateSyncsFirst in listOf(true, false)) {
            server.loseEverything()
            val (used, late) = Phone() to Phone()
            val id = used.add("Visa")
            for (phone in listOf(used, late)) {
                phone.send(Command.OpenApp)
                phone.synced()
            }
            val picked = DAY + DatePeriod(days = 6)
            used.send(Command.PickDate(id, picked), MORNING + 1.hours)
            late.send(Command.OpenApp, MORNING + 2.days)
            late.edit(id, MORNING + 2.days) { it.copy(notes = "Bring photos") }

            val order = if (lateSyncsFirst) listOf(late, used) else listOf(used, late)
            (order + order).forEach { it.synced() }

            for (phone in order) {
                assertEquals(picked, phone.task(id).plannedDate)
                assertEquals("Bring photos", phone.task(id).notes)
                assertEquals(0, phone.task(id).pushCount)
            }
        }
    }

    @Test
    fun aRepeatFinishedOnTwoPhonesGoesOnOnce() = runTest {
        val (a, b) = Phone() to Phone()
        val id = a.addDaily("Gym")
        a.synced()
        b.synced()

        a.send(Command.Complete(id), MORNING + 1.hours)
        b.send(Command.Complete(id), MORNING + 2.hours)
        listOf(a, b, a).forEach { it.synced() }

        assertEquals(1, a.open().size)
        assertEquals(a.open(), b.open())
    }

    /** An app from before that gave the next one a random id. */
    @Test
    fun theSecondRepeatOfAnOlderAppGoes() = runTest {
        val (a, b) = Phone() to Phone()
        val id = a.addDaily("Gym")
        a.synced()
        b.synced()
        a.send(Command.Complete(id), MORNING + 1.hours)
        val next = a.open().single().id
        a.synced()
        val body = server.rows.getValue(RowKey(TASK, next.value))
        val late = JsonPrimitive((MORNING + 2.hours).toString())
        server.put(
            RowKey(TASK, "random"),
            JsonObject(
                body + mapOf(
                    "id" to JsonPrimitive("random"),
                    "createdAt" to late,
                    "updatedAt" to late
                )
            )
        )

        listOf(a, b, a).forEach { it.synced() }

        for (phone in listOf(a, b)) assertEquals(listOf(next), phone.open().map { it.id })
        assertTrue(server.rows.getValue(RowKey(TASK, "random")).isDeleted)
        assertEquals(emptyList(), a.store.changes() + b.store.changes())
    }

    @Test
    fun aSeriesThatOnePhoneDeletedEndsAlthoughTheOtherFinishedIt() = runTest {
        for (deletedSyncsFirst in listOf(true, false)) {
            server.loseEverything()
            val (deleted, finished) = Phone() to Phone()
            val id = deleted.addDaily("Gym")
            deleted.synced()
            finished.synced()
            deleted.send(Command.Delete(id, Occurrences.ALL), MORNING + 1.hours)
            finished.send(Command.Complete(id), MORNING + 2.hours)

            val order = listOf(deleted, finished).let {
                if (deletedSyncsFirst) it else it.reversed()
            }
            (order + order).forEach { it.synced() }

            for (phone in order) assertEquals(emptyList(), phone.tasks())
        }
    }

    @Test
    fun theRecordWithMoreDoneStays() = runTest {
        for (idleSyncsFirst in listOf(true, false)) {
            server.loseEverything()
            val (busy, idle) = Phone() to Phone()
            val id = busy.add("Visa", tier = Tier.MAIN)
            busy.send(Command.OpenApp)
            busy.synced()
            idle.synced()
            idle.send(Command.OpenApp)
            busy.send(Command.Complete(id), MORNING + 1.hours)
            listOf(busy, idle).forEach { it.send(Command.OpenApp, MORNING + 1.days) }

            val order = listOf(idle, busy).let { if (idleSyncsFirst) it else it.reversed() }
            (order + order).forEach { it.synced() }

            for (phone in order) {
                val record = phone.repository.state.first().records.single()
                assertEquals(DayRecord(DAY, mainTotal = 1, mainDone = 1), record)
            }
        }
    }

    @Test
    fun aStepThatTwoPhonesRemovedKeepsTheLaterTime() = runTest {
        for (lateSyncsFirst in listOf(true, false)) {
            server.loseEverything()
            val (early, late) = Phone() to Phone()
            early.send(Command.AddItem(early.add("Visa"), "Photos"))
            early.synced()
            late.synced()
            val item = early.repository.state.first().checklist.single().id
            early.send(Command.RemoveItem(item), MORNING + 1.hours)
            late.send(Command.RemoveItem(item), MORNING + 2.hours)

            val order = listOf(late, early).let { if (lateSyncsFirst) it else it.reversed() }
            (order + order).forEach { it.synced() }

            for (phone in order) {
                val row = phone.database.syncDao().items().single()
                assertEquals(MORNING + 2.hours, row.deletedAt)
            }
        }
    }

    @Test
    fun aStepOfATaskThatTheOtherPhoneDeletedIsGoneToo() = runTest {
        val (a, b) = Phone() to Phone()
        val id = a.add("Visa")
        a.synced()
        b.synced()
        a.send(Command.Delete(id), MORNING + 1.hours)
        b.send(Command.AddItem(id, "Secret step"), MORNING + 2.hours)

        listOf(b, a, b, a).forEach { it.synced() }

        assertFalse("Secret" in server.rows.toString())
        for (phone in listOf(a, b)) {
            assertTrue(phone.database.syncDao().items().all { it.deletedAt != null })
        }
    }

    @Test
    fun undoKeepsWhatASyncBroughtInBetween() = runTest {
        val (a, b) = Phone() to Phone()
        val id = a.add("Visa")
        a.synced()
        b.synced()
        val done = a.send(Command.Complete(id), MORNING + 1.hours)
        b.edit(id, MORNING + 1.hours) { it.copy(notes = "Bring photos") }
        b.synced()
        a.synced()

        a.repository.undo(done, MORNING + 2.hours)
        listOf(a, b).forEach { it.synced() }

        for (phone in listOf(a, b)) {
            assertEquals(TaskStatus.Open, phone.task(id).status)
            assertEquals("Bring photos", phone.task(id).notes)
        }
    }

    @Test
    fun aDeletedTaskComesBackWithUndoAlthoughASyncCameBefore() = runTest {
        val (a, b) = Phone() to Phone()
        val id = a.add("Visa")
        a.edit(id, MORNING) { it.copy(notes = "Bring photos") }
        val before = a.task(id)
        val deleted = a.send(Command.Delete(id), MORNING + 1.hours)
        a.synced()

        a.repository.undo(deleted, MORNING + 1.hours)
        listOf(a, b).forEach { it.synced() }

        for (phone in listOf(a, b)) assertEquals(before, phone.task(id))
    }

    /** The phone whose clock was once a year ahead gets a real day back with the next one. */
    @Test
    fun aDayFromTheFutureIsNotTaken() = runTest {
        suspend fun Phone.lastDay() = repository.state.first().day.lastRolloverDate
        val (wrong, right) = Phone() to Phone()
        wrong.send(Command.OpenApp, MORNING + 365.days)
        wrong.synced()

        right.send(Command.OpenApp)
        right.synced()
        assertEquals(DAY, right.lastDay())
        assertEquals(emptyList(), right.store.changes())

        right.send(Command.OpenApp, MORNING + 1.days)
        listOf(right, wrong, right).forEach { it.synced() }

        for (phone in listOf(right, wrong)) {
            assertEquals(DAY + DatePeriod(days = 1), phone.lastDay())
            assertEquals(emptyList(), phone.store.changes())
        }
    }

    @Test
    fun aServerThatLostItsDataAndCountedOnGetsEverythingBack() = runTest {
        val (a, b) = Phone() to Phone()
        a.add("Old")
        listOf(a, b).forEach { it.synced() }
        server.loseEverything()
        repeat(3) {
            b.add("New $it")
            b.synced()
        }

        a.synced()

        assertEquals(4, server.rows.keys.count { it.kind == TASK })
        assertEquals(4, a.tasks().size)
    }

    @Test
    fun aServerThatDoesNotNameItsCountWorksAsBefore() = runTest {
        server.tellsCount = false
        val a = Phone()
        a.add("Visa")
        a.synced()
        assertEquals(SyncOutcome.Done(0, 0), a.sync())
        server.tellsCount = true
        assertEquals(SyncOutcome.Done(0, 0), a.sync())
        server.loseEverything()

        a.synced()

        assertEquals(1, server.rows.keys.count { it.kind == TASK })
    }

    @Test
    fun aDayThatBothPhonesOpenedIsInTheHistoryOnceAlsoWhenOurDayWins() = runTest {
        val (a, b) = Phone() to Phone()
        val id = a.add("Visa")
        listOf(a, b).forEach {
            it.send(Command.OpenApp)
            it.synced()
        }
        listOf(a, b).forEach { it.send(Command.OpenApp, MORNING + 1.days) }
        b.send(Command.PickDate(id, DAY + DatePeriod(days = 5)), MORNING + 1.days + 1.hours)

        listOf(a, b, a).forEach { it.synced() }

        for (phone in listOf(a, b)) assertEquals(1, phone.pushes(id).count { it.auto })
    }

    @Test
    fun noticesThatTwoPhonesMuteAreBothMuted() = runTest {
        val (a, b) = Phone() to Phone()
        listOf(a, b).forEach { it.synced() }
        a.settings.update { it.copy(mutedNotices = it.mutedNotices + NoticeKind.LOCK_IN) }
        b.settings.update { it.copy(mutedNotices = it.mutedNotices + NoticeKind.WRAP_UP) }

        listOf(a, b, a).forEach { it.synced() }

        val expected = NoticeKind.OFF_AT_FIRST + NoticeKind.LOCK_IN + NoticeKind.WRAP_UP
        for (phone in listOf(a, b)) {
            assertEquals(expected, phone.settings.settings.value.mutedNotices)
        }
    }

    @Test
    fun settingsThatABrokenFileLostComeBackAndAreNotSent() = runTest {
        val (a, b) = Phone() to Phone()
        a.settings.update { it.copy(theme = ThemeMode.LIGHT, wording = WordingMode.CLASSIC) }
        listOf(a, b).forEach { it.synced() }

        a.settings.lose()
        a.settings.update { it.copy(theme = ThemeMode.SYSTEM) }
        // The app was started again since then.
        RoomSyncStore(a.database, a.settings, clock).begin(ME)
        listOf(a, b).forEach { it.synced() }

        for (phone in listOf(a, b)) {
            assertEquals(ThemeMode.SYSTEM, phone.settings.settings.value.theme)
            assertEquals(WordingMode.CLASSIC, phone.settings.settings.value.wording)
        }
    }

    @Test
    fun aUserWithSideQuestsAloneKeepsTheDay() = runTest {
        val (old, used) = Phone() to Phone()
        old.send(Command.OpenApp)
        old.synced()
        used.add("Gym")
        val today = MORNING + 20.days
        used.send(Command.OpenApp)
        used.send(Command.OpenApp, today)

        used.synced()

        assertEquals(
            DAY + DatePeriod(days = 20),
            used.repository.state.first().day.lastRolloverDate
        )
    }

    @Test
    fun theLogNamesTheProblemAndTheKindOfRow() = runTest {
        val a = Phone()
        server.put(RowKey(TASK, "x"), JsonObject(mapOf("id" to JsonPrimitive("x"))))

        a.sync()

        val expected = "SYNC_FAILED PROBLEM=APP_TOO_OLD ABOUT=TASK"
        assertEquals(expected, a.logger.entries.single().text)
    }

    /** What each of two phones does offline to one daily task. */
    private suspend fun daily(
        first: (TaskId) -> Command,
        second: (TaskId) -> Command,
        secondSyncsFirst: Boolean
    ): List<Phone> {
        server.loseEverything()
        val (a, b) = Phone() to Phone()
        val id = a.addDaily("Gym")
        a.synced()
        b.synced()
        a.send(first(id), MORNING + 1.hours)
        b.send(second(id), MORNING + 2.hours)
        val order = if (secondSyncsFirst) listOf(b, a) else listOf(a, b)
        (order + order).forEach { it.synced() }
        assertEquals(a.tasks().sortedBy { it.id.value }, b.tasks().sortedBy { it.id.value })
        return order
    }

    private suspend fun Phone.openDays() = open().map { it.plannedDate }

    @Test
    fun aRepeatThatLeftOnOnePhoneAndWasFinishedOnTheOtherGoesOnOnce() = runTest {
        for (leave in WAYS_OUT) {
            for (finishedFirst in listOf(true, false)) {
                val phones = daily(
                    { leave(it, Occurrences.ONLY_THIS) },
                    Command::Complete,
                    finishedFirst
                )
                for (phone in phones) {
                    val repeating = phone.open().filter { it.repeatRule != null }
                    assertEquals(
                        listOf(DAY + DatePeriod(days = 1)),
                        repeating.map {
                            it.plannedDate
                        }
                    )
                }
            }
        }
    }

    @Test
    fun aRepeatThatLeftOnBothPhonesGoesOnOnce() = runTest {
        for (leave in WAYS_OUT) {
            val once = { id: TaskId -> leave(id, Occurrences.ONLY_THIS) }
            val inVault = if (once(TaskId("a")) is Command.SendToVault) 1 else 0
            for (secondFirst in listOf(true, false)) {
                for (phone in daily(once, once, secondFirst)) {
                    assertEquals(inVault, phone.openDays().count { it == null })
                    assertEquals(
                        listOf(DAY + DatePeriod(days = 1)),
                        phone.openDays().filterNotNull()
                    )
                }
            }
        }
    }

    @Test
    fun aSeriesThatOnePhoneEndedIsOverAlthoughTheOtherFinishedIt() = runTest {
        for (leave in WAYS_OUT) {
            for (finishedFirst in listOf(true, false)) {
                val phones =
                    daily({ leave(it, Occurrences.ALL) }, Command::Complete, finishedFirst)
                for (phone in phones) {
                    assertEquals(emptyList(), phone.open().filter { it.repeatRule != null })
                }
            }
        }
    }

    @Test
    fun undoOfTheEndOfASeriesIsNotUndoneByTheNextSync() = runTest {
        for (leave in WAYS_OUT) {
            server.loseEverything()
            val (a, b) = Phone() to Phone()
            val id = a.addDaily("Gym")
            a.synced()
            b.synced()
            val before = a.task(id)
            val ended = a.send(leave(id, Occurrences.ALL), MORNING + 1.hours)
            a.synced()
            b.synced()

            a.repository.undo(ended, MORNING + 2.hours)
            listOf(a, b, a).forEach { it.synced() }
            assertEquals(before, b.task(id))

            b.send(Command.Complete(id), MORNING + 3.hours)
            listOf(b, a, b).forEach { it.synced() }
            for (phone in listOf(a, b)) assertEquals(1, phone.open().size)
        }
    }

    private companion object {
        val WAYS_OUT: List<(TaskId, Occurrences) -> Command> =
            listOf(Command::SendToVault, Command::LetGo, Command::Delete)
    }
}
