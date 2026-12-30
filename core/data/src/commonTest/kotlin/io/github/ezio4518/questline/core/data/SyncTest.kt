package io.github.ezio4518.questline.core.data

import io.github.ezio4518.questline.core.model.Area
import io.github.ezio4518.questline.core.model.InboxSource
import io.github.ezio4518.questline.core.model.Rank
import io.github.ezio4518.questline.core.model.Task
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.model.TaskStatus
import io.github.ezio4518.questline.core.model.ThemeMode
import io.github.ezio4518.questline.core.model.Tier
import io.github.ezio4518.questline.core.model.WordingMode
import io.github.ezio4518.questline.core.rules.Command
import io.github.ezio4518.questline.core.rules.NewTask
import io.github.ezio4518.questline.core.rules.TaskDetails
import io.github.ezio4518.questline.core.sync.RowKey
import io.github.ezio4518.questline.core.sync.SyncOutcome
import io.github.ezio4518.questline.core.sync.SyncProblem
import io.github.ezio4518.questline.core.testing.exampleItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.plus
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal class SyncTest : SyncedPhones() {
    @Test
    fun aNewPhoneGetsEverythingBack() = runTest {
        val old = Phone()
        val id = old.add("Visa", tier = Tier.MAIN)
        old.send(Command.AddItem(id, "Photos"))
        old.send(Command.Push(id, confirmed = true))
        old.send(Command.Complete(old.add("Gym")))
        old.send(Command.OpenApp)
        old.settings.update { it.copy(theme = ThemeMode.LIGHT, wording = WordingMode.CLASSIC) }
        old.synced()

        val new = Phone()
        new.synced()

        assertEquals(old.repository.state.first(), new.repository.state.first())
        assertEquals(old.pushes(id), new.pushes(id))
        assertEquals(1, new.pushes(id).size)
        assertEquals(old.settings.settings.value, new.settings.settings.value)
        assertEquals(SyncOutcome.Done(0, 0), new.sync())
    }

    @Test
    fun changesOfOneTaskOnTwoPhonesAreBothKept() = runTest {
        val (a, b) = Phone() to Phone()
        val id = a.add("Visa")
        a.synced()
        b.synced()

        a.edit(id, MORNING + 1.hours) { it.copy(notes = "Bring photos") }
        b.send(Command.Complete(id), MORNING + 2.hours)
        b.synced()
        a.synced()
        b.synced()

        for (phone in listOf(a, b)) {
            assertEquals("Bring photos", phone.task(id).notes)
            assertTrue(phone.task(id).status is TaskStatus.Done)
        }
    }

    @Test
    fun theLaterTitleWinsWhoeverSyncsFirst() = runTest {
        for (lateSyncsFirst in listOf(true, false)) {
            server.loseEverything()
            val (early, late) = Phone() to Phone()
            val id = early.add("Visa")
            early.synced()
            late.synced()
            early.edit(id, MORNING + 1.hours) { it.copy(title = "Early") }
            late.edit(id, MORNING + 2.hours) { it.copy(title = "Late") }

            val order = if (lateSyncsFirst) listOf(late, early) else listOf(early, late)
            (order + order).forEach { it.synced() }

            assertEquals(listOf("Late", "Late"), order.map { it.task(id).title })
        }
    }

    @Test
    fun aDecisionIsTakenAsAWhole() = runTest {
        val (a, b) = Phone() to Phone()
        val (closed, moved) = a.add("Visa") to a.add("Gym", tier = Tier.MAIN)
        a.synced()
        b.synced()

        a.send(Command.Complete(closed), MORNING + 1.hours)
        a.send(Command.Push(moved, confirmed = true), MORNING + 1.hours)
        b.send(Command.LetGo(closed), MORNING + 2.hours)
        b.send(Command.SendToVault(moved), MORNING + 2.hours)
        listOf(a, b, a).forEach { it.synced() }

        for (phone in listOf(a, b)) {
            val rows = phone.database.syncDao().tasks().associateBy { TaskId(it.id) }
            assertEquals(StoredStatus.DROPPED, rows.getValue(closed).status)
            assertNull(rows.getValue(closed).outcome)
            assertNull(rows.getValue(moved).plannedDate)
            assertEquals(0, rows.getValue(moved).pushCount)
        }
    }

    @Test
    fun aDayThatIsOverStaysOver() = runTest {
        val (ahead, behind) = Phone() to Phone()
        ahead.send(Command.OpenApp)
        ahead.synced()
        behind.synced()

        ahead.send(Command.OpenApp, MORNING + 2.days)
        behind.send(Command.OpenApp, MORNING + 1.days)
        listOf(behind, ahead, behind).forEach { it.synced() }

        for (phone in listOf(ahead, behind)) {
            assertEquals(
                DAY + DatePeriod(days = 2),
                phone.repository.state.first().day.lastRolloverDate
            )
        }
    }

    @Test
    fun aRepeatIsSentAfterTheTaskBeforeIt() = runTest {
        val a = Phone()
        a.send(Command.Add(NewTask(TaskDetails("Gym", repeatRule = everyDay), DAY)))
        repeat(4) { day ->
            val open = a.tasks().first { it.status == TaskStatus.Open }
            a.send(Command.Complete(open.id), MORNING + day.days)
        }

        val sent = a.store.changes().filter { it.key.kind == TASK }.map { it.key.id }
        val before = a.database.syncDao().tasks().associate { it.id to it.repeatOf }

        assertEquals(5, sent.size)
        sent.drop(1).zip(sent).forEach { (repeat, first) -> assertEquals(first, before[repeat]) }
    }

    @Test
    fun aRolloverNeverWinsOverADecisionOnTheOtherPhone() = runTest {
        val (used, forgotten) = Phone() to Phone()
        val id = used.add("Visa")
        used.send(Command.OpenApp)
        used.synced()
        forgotten.synced()

        val nextDay = MORNING + 1.days
        used.send(Command.OpenApp, nextDay)
        used.send(Command.PickDate(id, DAY + DatePeriod(days = 6)), nextDay + 1.hours)
        used.synced()
        // It was offline, so it moves the task to its own today first.
        forgotten.send(Command.OpenApp, MORNING + 2.days)
        assertEquals(DAY + DatePeriod(days = 2), forgotten.task(id).plannedDate)
        forgotten.synced()
        used.synced()

        assertEquals(DAY + DatePeriod(days = 6), forgotten.task(id).plannedDate)
        assertEquals(used.task(id), forgotten.task(id))
        assertEquals(used.pushes(id), forgotten.pushes(id))
    }

    @Test
    fun aDayThatBothPhonesOpenedCountsOnePush() = runTest {
        val (a, b) = Phone() to Phone()
        val id = a.add("Visa")
        a.send(Command.OpenApp)
        a.synced()
        b.synced()

        listOf(a, b).forEach { it.send(Command.OpenApp, MORNING + 1.days) }
        listOf(a, b, a).forEach { it.synced() }

        for (phone in listOf(a, b)) {
            assertEquals(1, phone.task(id).pushCount)
            assertEquals(1, phone.pushes(id).size)
        }
    }

    @Test
    fun aTaskFromBeforeTodayComesAlongAfterTheSync() = runTest {
        val (a, b) = Phone() to Phone()
        b.send(Command.OpenApp)
        val id = a.add("Visa")
        a.synced()
        val nextDay = MORNING + 1.days
        b.send(Command.OpenApp, nextDay)
        b.synced()

        b.send(Command.OpenApp, nextDay)

        assertEquals(DAY + DatePeriod(days = 1), b.task(id).plannedDate)
    }

    @Test
    fun aDeletedTaskIsGoneEverywhereAndItsTextToo() = runTest {
        val (a, b) = Phone() to Phone()
        val id = a.add("Secret")
        a.edit(id, MORNING) { it.copy(notes = "Very secret") }
        a.send(Command.AddItem(id, "Secret step"))
        a.synced()
        b.synced()

        a.send(Command.Delete(id), MORNING + 1.hours)
        a.synced()
        b.synced()

        assertEquals(emptyList(), b.tasks())
        assertFalse("ecret" in server.rows.toString())
        assertFalse("ecret" in "${b.database.syncDao().tasks()} ${b.database.syncDao().items()}")
        assertEquals(SyncOutcome.Done(0, 0), a.sync())
    }

    @Test
    fun aPhoneThatIsSlowerPullsAgain() = runTest {
        val (a, b) = Phone() to Phone()
        a.add("From a")
        b.add("From b")
        server.beforeNextPush = { b.synced() }

        a.synced()
        b.synced()

        assertEquals(setOf("From a", "From b"), a.tasks().map { it.title }.toSet())
        assertEquals(a.tasks().toSet(), b.tasks().toSet())
    }

    @Test
    fun aLostAnswerChangesNothing() = runTest {
        val a = Phone()
        a.add("Visa")
        server.losesNextAnswer = true

        assertEquals(SyncOutcome.Failed(SyncProblem.OFFLINE), a.sync())
        a.synced()

        assertEquals(listOf("Visa"), a.tasks().map { it.title })
        assertEquals(SyncOutcome.Done(0, 0), a.sync())
        assertEquals(emptyList(), a.logger.entries)
    }

    @Test
    fun aChangeDuringThePushGoesWithTheNextOne() = runTest {
        val a = Phone()
        val id = a.add("Visa")
        server.beforeNextPush = { a.edit(id, MORNING + 1.hours) { it.copy(title = "Newer") } }
        a.synced()

        assertEquals("Newer", a.task(id).title)
        assertEquals(SyncOutcome.Done(received = 0, sent = 1), a.sync())
    }

    @Test
    fun manyRowsGoInSeveralPushes() = runTest {
        val a = Phone()
        repeat(1200) { a.database.taskDao().save(a.exampleTask("t$it")) }
        a.synced()
        val b = Phone()
        b.synced()

        assertEquals(3, server.revision)
        assertEquals(1200, b.database.syncDao().tasks().size)
    }

    private fun Phone.exampleTask(id: String) = Task(
        TaskId(id),
        "Task $id of ${phones.indexOf(this)}",
        Tier.SIDE,
        Rank("i"),
        createdAt = MORNING
    ).toEntity(MORNING)

    @Test
    fun anOlderAppStopsAndLosesNothing() = runTest {
        val a = Phone()
        val id = a.add("Visa")
        a.synced()
        val key = RowKey(TASK, id.value)
        val body = server.rows.getValue(key)
        server.put(key, JsonObject(body + ("tier" to JsonPrimitive("LEGENDARY"))))
        a.add("Mine")

        assertEquals(SyncOutcome.Failed(SyncProblem.APP_TOO_OLD), a.sync())
        assertEquals(SyncOutcome.Failed(SyncProblem.APP_TOO_OLD), a.sync())
        assertEquals(setOf("Visa", "Mine"), a.tasks().map { it.title }.toSet())
        assertEquals("LEGENDARY", (server.rows.getValue(key)["tier"] as JsonPrimitive).content)
    }

    @Test
    fun aKindOfANewerAppWaitsForTheUpdate() = runTest {
        val a = Phone()
        val habit = RowKey("habit", "h")
        server.put(habit, JsonObject(mapOf("days" to JsonPrimitive(3))))
        a.add("Visa")
        a.synced()
        assertEquals(2, server.rows.keys.count { it.kind == TASK || it == habit })
        assertEquals(emptyList(), a.store.changes())

        // What an app from before the inbox kept of it.
        val b = Phone()
        b.inbox.found(listOf(exampleItem(1)), MORNING)
        b.synced()
        val item = server.rows.entries.single { it.key.kind == "inbox_item" }
        a.database.syncDao()
            .save(SyncBaseEntity(item.key.kind, item.key.id, item.value.toString()))

        RoomSyncStore(a.database, a.settings, clock).begin(ME)
        assertEquals(listOf(exampleItem(1)), a.inbox.waiting.first())
    }

    @Test
    fun twoPhonesThatFindOneItemKeepOneRow() = runTest {
        val a = Phone()
        val b = Phone()
        val task = a.add("PLAT-1 Item 1")
        listOf(a, b).forEach { it.inbox.found(listOf(exampleItem(1), exampleItem(2)), MORNING) }
        a.inbox.dismiss(exampleItem(1).id, MORNING + 1.hours)
        a.inbox.taken(exampleItem(2).id, task, MORNING + 1.hours)
        // Its clock is ahead, and its user did nothing.
        val renamed = listOf(exampleItem(1, "New"), exampleItem(2, "New"))
        b.inbox.found(renamed, MORNING + 2.hours)

        listOf(a, b, a).forEach { it.synced() }

        assertEquals(2, server.rows.keys.count { it.kind == "inbox_item" })
        for (phone in listOf(a, b)) {
            assertEquals(emptyList(), phone.inbox.waiting.first())
            val followed = phone.inbox.followed(InboxSource.JIRA, "me").associateBy { it.item.id }
            assertEquals(renamed.toSet(), followed.values.map { it.item }.toSet())
            assertEquals(task, followed.getValue(exampleItem(2).id).taskId)
        }
    }

    @Test
    fun whatIsOverLeavesNoTextOnTheServer() = runTest {
        val a = Phone()
        val b = Phone()
        a.inbox.found(listOf(exampleItem(1, "Secret plan")), MORNING)
        listOf(a, b).forEach { it.synced() }
        b.inbox.left(listOf(exampleItem(1).id), MORNING + 1.hours)
        listOf(b, a).forEach { it.synced() }

        assertEquals(emptyList(), a.inbox.waiting.first())
        assertFalse("Secret" in server.rows.toString())
    }

    @Test
    fun aNewTitleDoesNotComeBackForAnItemThatIsOver() = runTest {
        val a = Phone()
        val b = Phone()
        a.inbox.found(listOf(exampleItem(1)), MORNING)
        listOf(a, b).forEach { it.synced() }
        b.inbox.left(listOf(exampleItem(1).id), MORNING + 1.hours)
        a.inbox.found(listOf(exampleItem(1, "Secret plan")), MORNING + 2.hours)
        listOf(b, a, b).forEach { it.synced() }

        assertFalse("Secret" in server.rows.toString())
        assertEquals("", b.database.syncDao().inbox().single().title)
    }

    @Test
    fun aStatusOfANewerAppIsLeftAlone() = runTest {
        val a = Phone()
        a.inbox.found(listOf(exampleItem(1), exampleItem(2)), MORNING)
        a.synced()
        val key = server.rows.keys.single { it.id == exampleItem(1).id.value }
        val snoozed = JsonPrimitive("SNOOZED")
        server.put(key, JsonObject(server.rows.getValue(key) + ("status" to snoozed)))

        val b = Phone()
        listOf(a, b).forEach { it.synced() }
        a.inbox.found(listOf(exampleItem(1, "New")), MORNING + 1.hours)
        a.synced()

        for (phone in listOf(a, b)) {
            assertEquals(listOf(exampleItem(2)), phone.inbox.waiting.first())
        }
        assertEquals(snoozed, server.rows.getValue(key)["status"])
    }

    /** As an app that knows no areas made it, also in what [phones] keep of the last sync. */
    private suspend fun forgetThatThereAreAreas(id: TaskId, vararg phones: Phone) {
        val key = RowKey(TASK, id.value)
        val body = JsonObject(server.rows.getValue(key) - "area")
        server.put(key, body)
        phones.forEach {
            it.database.syncDao().save(SyncBaseEntity(key.kind, key.id, body.toString()))
        }
    }

    @Test
    fun aTaskWithoutTheAreaFieldCanStillBeRead() = runTest {
        val a = Phone()
        val id = a.add("Visa")
        a.synced()
        forgetThatThereAreAreas(id)

        val b = Phone()
        val first = assertIs<SyncOutcome.Done>(b.sync())
        assertNull(b.task(id).area)
        assertEquals(0, first.sent, "Nobody changed the task")

        b.edit(id, MORNING + 1.hours) { it.copy(area = Area.WORK) }
        b.synced()
        a.synced()
        assertEquals(Area.WORK, a.task(id).area)
    }

    @Test
    fun aLaterTitleOfAnotherPhoneLeavesTheFirstAreaOfATaskAlone() = runTest {
        val (a, b) = Phone() to Phone()
        val id = a.add("Visa")
        listOf(a, b).forEach { it.synced() }
        forgetThatThereAreAreas(id, a, b)

        a.edit(id, MORNING + 1.hours) { it.copy(area = Area.WORK) }
        b.edit(id, MORNING + 2.hours) { it.copy(title = "Visa form") }
        listOf(a, b, a).forEach { it.synced() }

        for (phone in listOf(a, b)) {
            assertEquals(Area.WORK, phone.task(id).area)
            assertEquals("Visa form", phone.task(id).title)
        }
    }

    @Test
    fun anAreaThatWasTakenAwayIsGoneEverywhere() = runTest {
        val (a, b) = Phone() to Phone()
        val id = a.add("Visa")
        a.edit(id, MORNING + 1.hours) { it.copy(area = Area.WORK) }
        listOf(a, b).forEach { it.synced() }

        b.edit(id, MORNING + 2.hours) { it.copy(area = null) }
        listOf(b, a).forEach { it.synced() }

        assertNull(a.task(id).area)
    }

    /** It sends every field back that it doesn't know, or none of them for a task of its own. */
    @Test
    fun anOlderAppBesideThisOneTakesNoAreaAway() = runTest {
        val a = Phone()
        val id = a.add("Visa")
        a.edit(id, MORNING + 1.hours) { it.copy(area = Area.WORK) }
        a.synced()

        val body = server.rows.getValue(RowKey(TASK, id.value))
        fun edited(title: String, at: Instant) = JsonObject(
            body + ("title" to JsonPrimitive(title)) + (UPDATED_AT to JsonPrimitive("$at"))
        )
        server.put(RowKey(TASK, id.value), edited("Visa form", MORNING + 2.hours))
        a.synced()
        assertEquals(Area.WORK, a.task(id).area)

        val withoutArea = JsonObject(edited("Visa again", MORNING + 3.hours) - "area")
        server.put(RowKey(TASK, id.value), withoutArea)
        a.synced()
        assertEquals("Visa again" to Area.WORK, a.task(id).run { title to area })
        assertEquals(
            JsonPrimitive(Area.WORK.name),
            server.rows.getValue(RowKey(TASK, id.value))["area"]
        )
    }

    @Test
    fun aFieldOfANewerAppIsSentBackUntouched() = runTest {
        val a = Phone()
        val id = a.add("Visa")
        a.synced()
        val key = RowKey(TASK, id.value)
        server.put(key, JsonObject(server.rows.getValue(key) + ("color" to JsonPrimitive("red"))))
        a.synced()

        a.edit(id, MORNING + 1.hours) { it.copy(title = "New") }
        a.synced()

        assertEquals(JsonPrimitive("red"), server.rows.getValue(key)["color"])
        assertEquals(JsonPrimitive("New"), server.rows.getValue(key)["title"])
    }

    @Test
    fun aServerThatLostItsDataGetsItBack() = runTest {
        val a = Phone()
        a.add("Visa")
        a.synced()
        server.loseEverything()

        a.synced()

        val b = Phone()
        b.synced()
        assertEquals(a.tasks(), b.tasks())
    }

    @Test
    fun anotherAccountGetsTheTasksOfThisPhone() = runTest {
        val a = Phone()
        a.add("Visa")
        a.synced()
        val sent = server.rows
        server.loseEverything()

        assertTrue(a.sync("somebody else") is SyncOutcome.Done)

        assertEquals(sent, server.rows)
    }

    @Test
    fun ownSettingsStayWhenTheOtherPhoneChangedNone() = runTest {
        val a = Phone()
        a.synced()
        val b = Phone()
        b.settings.update { it.copy(theme = ThemeMode.LIGHT) }
        b.settings.update { it.copy(shareUsage = true) }

        listOf(b, a).forEach { it.synced() }

        assertEquals(ThemeMode.LIGHT, a.settings.settings.value.theme)
        assertEquals(ThemeMode.LIGHT, b.settings.settings.value.theme)
        assertFalse(a.settings.settings.value.shareUsage, "Each phone asks for this by itself")
    }

    @Test
    fun settingsThatCannotBeSavedAreTriedAgain() = runTest {
        val a = Phone()
        a.settings.update { it.copy(theme = ThemeMode.LIGHT) }
        a.add("Visa")
        a.synced()
        val b = Phone()
        b.settings.isFull = true

        assertEquals(SyncOutcome.Failed(SyncProblem.OTHER), b.sync())
        assertEquals(emptyList(), b.tasks())
        assertNull(b.database.syncDao().bases().firstOrNull())

        b.settings.isFull = false
        b.synced()
        assertEquals(ThemeMode.LIGHT, b.settings.settings.value.theme)
        assertEquals(1, b.tasks().size)
    }
}
