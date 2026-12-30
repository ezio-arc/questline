package io.github.ezio4518.questline.core.data

import androidx.room3.Room
import io.github.ezio4518.questline.core.connect.ConnectProblem
import io.github.ezio4518.questline.core.connect.Login
import io.github.ezio4518.questline.core.connect.OldNames
import io.github.ezio4518.questline.core.connect.Outcome
import io.github.ezio4518.questline.core.connect.Secret
import io.github.ezio4518.questline.core.model.InboxItem
import io.github.ezio4518.questline.core.model.InboxItemId
import io.github.ezio4518.questline.core.model.InboxSource
import io.github.ezio4518.questline.core.model.Outcome as TaskOutcome
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.model.TaskStatus
import io.github.ezio4518.questline.core.rules.Command
import io.github.ezio4518.questline.core.rules.NewTask
import io.github.ezio4518.questline.core.rules.TaskDetails
import io.github.ezio4518.questline.core.rules.parseQuickAdd
import io.github.ezio4518.questline.core.rules.toNewTask
import io.github.ezio4518.questline.core.sync.SyncEngine
import io.github.ezio4518.questline.core.testing.FakeClock
import io.github.ezio4518.questline.core.testing.FakeConnector
import io.github.ezio4518.questline.core.testing.FakeSyncServer
import io.github.ezio4518.questline.core.testing.InMemoryConnectionStore
import io.github.ezio4518.questline.core.testing.InMemorySettingsRepository
import io.github.ezio4518.questline.core.testing.RecordingLogger
import io.github.ezio4518.questline.core.testing.exampleItem
import io.github.ezio4518.questline.core.testing.testQuests
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlin.time.TestTimeSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.minus

private val NOON = Instant.parse("2026-12-24T12:00:00Z")
private val LOGIN = Login(Secret("me"))

/** Connections with the real database, and a service that answers as the test wants. */
@OptIn(ExperimentalCoroutinesApi::class)
class ConnectionsTest {
    private val database = Room.inMemoryDatabaseBuilder<QuestlineDatabase>().open()
    private val storage = Storage(database, InMemorySettingsRepository())
    private val inbox = storage.inbox
    private val clock = FakeClock(NOON)
    private val time = TestTimeSource()
    private val jira = FakeConnector()
    private val store = InMemoryConnectionStore()
    private val logger = RecordingLogger()

    private inner class Device(scope: CoroutineScope) {
        val quests = testQuests(storage.tasks, scope, clock)
        val connections = Connections(
            listOf(jira, FakeConnector(InboxSource.GITHUB)),
            store,
            inbox,
            quests,
            scope,
            logger,
            clock,
            time
        )

        suspend fun look() {
            time += 2.minutes
            clock.instant += 2.minutes
            connections.refresh()
        }

        suspend fun state() = connections.state.first().first { it.source == InboxSource.JIRA }

        /** The user makes a task of the first item. */
        suspend fun take(): TaskId {
            val title = inbox.waiting.first().first().title
            val today = quests.today()
            quests.send(Command.Add(parseQuickAdd(title, today).toNewTask()))
            val id = storage.tasks.state.first().tasks.first { it.title == title }.id
            inbox.taken(inbox.waiting.first().first().id, id, clock.now())
            return id
        }
    }

    private suspend fun TestScope.connected(vararg numbers: Int): Device {
        val device = Device(backgroundScope)
        jira.open = numbers.map { exampleItem(it) }
        assertNull(device.connections.connect(InboxSource.JIRA, LOGIN))
        device.look()
        return device
    }

    private suspend fun waiting() = inbox.waiting.first().map { it.key }

    private suspend fun statusOf(id: TaskId) =
        storage.tasks.state.first().tasks.first { it.id == id }.status

    @AfterTest
    fun close() = database.close()

    @Test
    fun aLookFillsTheInboxAndASecondOneChangesNothing() = runTest {
        val device = connected(1, 2)
        assertEquals(listOf("PLAT-2", "PLAT-1"), waiting())
        val rows = database.syncDao().inbox()

        device.look()
        assertEquals(rows, database.syncDao().inbox())
        assertEquals(ConnectionState(InboxSource.JIRA, "Asha"), device.state())
    }

    @Test
    fun aFinishedItemTicksItsTask() = runTest {
        val device = connected(1, 2)
        val task = device.take()
        assertEquals(listOf("PLAT-1"), waiting())

        jira.open = emptyList()
        jira.outcome = Outcome.Done()
        device.look()

        assertIs<TaskStatus.Done>(statusOf(task))
        assertEquals(emptyList(), waiting())
    }

    @Test
    fun nothingIsTickedWithoutAClearAnswer() = runTest {
        val device = connected(1, 2)
        val task = device.take()

        // The list misses both, and nobody says why.
        jira.open = emptyList()
        jira.outcome = Outcome.Unknown
        device.look()
        assertEquals(listOf("PLAT-1"), waiting())

        jira.outcome = Outcome.StillOpen
        device.look()
        assertEquals(listOf("PLAT-1"), waiting())

        jira.outcome = Outcome.Done()
        jira.problem = ConnectProblem.WRONG_TOKEN
        device.look()
        assertEquals(listOf("PLAT-1"), waiting())
        assertEquals(ConnectProblem.WRONG_TOKEN, device.state().problem)

        // Somebody else does it now.
        jira.problem = null
        jira.outcome = Outcome.NotMine
        device.look()
        assertEquals(emptyList(), waiting())
        assertEquals(TaskStatus.Open, statusOf(task))
        assertNull(device.state().problem)
    }

    @Test
    fun anItemComesBackWithADeletedTaskOrWhenItIsOpenedAgain() = runTest {
        val device = connected(1)
        val deleted = device.take()
        assertEquals(emptyList(), waiting())
        device.quests.send(Command.Delete(deleted))
        assertEquals(listOf("PLAT-1"), waiting())

        val task = device.take()
        jira.open = emptyList()
        jira.outcome = Outcome.NotMine
        device.look()
        jira.open = listOf(exampleItem(1))
        device.look()
        assertEquals(emptyList(), waiting(), "Its task is still open")

        device.quests.send(Command.Complete(task))
        jira.open = emptyList()
        device.look()
        jira.open = listOf(exampleItem(1))
        device.look()
        assertEquals(listOf("PLAT-1"), waiting())
    }

    @Test
    fun aDismissedItemStaysAwayUntilItWasDone() = runTest {
        val device = connected(1)
        inbox.dismiss(exampleItem(1).id, clock.now())
        jira.open = listOf(exampleItem(1, "A new title"))
        device.look()
        assertEquals(emptyList(), waiting())

        inbox.restore(exampleItem(1).id, clock.now())
        assertEquals("A new title", inbox.waiting.first().single().title)
        inbox.dismiss(exampleItem(1).id, clock.now())

        jira.open = emptyList()
        jira.outcome = Outcome.Done()
        device.look()
        jira.open = listOf(exampleItem(1))
        device.look()
        assertEquals(listOf("PLAT-1"), waiting())
    }

    @Test
    fun afterADisconnectTheTokenIsGoneAndTheTasksStay() = runTest {
        val device = connected(1, 2)
        val task = device.take()
        inbox.found(listOf(exampleItem(3, account = "somebody else")), clock.now())

        assertNull(device.connections.disconnect(InboxSource.JIRA))

        assertEquals(emptyList(), store.saved)
        assertEquals(listOf("PLAT-3"), waiting())
        assertEquals(TaskStatus.Open, statusOf(task))
        assertFalse(device.connections.isOn.first())
        val looks = jira.looks
        device.look()
        assertEquals(looks, jira.looks)
    }

    @Test
    fun aLoginThatIsRefusedOrNotSavedChangesNothing() = runTest {
        val device = Device(backgroundScope)
        jira.problem = ConnectProblem.NOT_ALLOWED
        assertEquals(
            ConnectProblem.NOT_ALLOWED,
            device.connections.connect(InboxSource.JIRA, LOGIN)
        )
        jira.problem = null
        store.isBroken = true
        assertEquals(
            ConnectProblem.NOT_SAVED,
            device.connections.connect(InboxSource.JIRA, LOGIN)
        )
        assertEquals(ConnectionState(InboxSource.JIRA), device.state())
    }

    @Test
    fun manyVisitsInAMinuteAreOneLook() = runTest {
        val device = connected(1)
        val looks = jira.looks
        repeat(3) { device.connections.refresh() }
        assertEquals(looks, jira.looks)
        time += 61.seconds
        device.connections.refresh()
        assertEquals(looks + 1, jira.looks)
    }

    @Test
    fun theTokenIsInNoFileAndNoText() = runTest {
        val login = Login(Secret("ghp-made-up"), site = "acme", email = "asha@example.com")
        val device = Device(backgroundScope)
        jira.open = listOf(exampleItem(1))
        device.connections.connect(InboxSource.JIRA, login)
        device.look()

        val said = listOf(
            storage.asJson(NOON),
            store.saved.toString(),
            store.saved.single().login.toString(),
            store.saved.single().login.token.toString(),
            device.state().toString(),
            logger.entries.joinToString { it.text }
        )
        assertEquals(emptyList(), said.filter { "made-up" in it || "asha@" in it })
    }

    @Test
    fun takingEverythingOffTheDeviceTakesTheInboxAndTheTokenToo() = runTest {
        val device = connected(1, 2)
        device.take()
        val eraser = DeviceEraser(device.connections, storage)

        assertFalse(eraser.eraseTasks(false), "The server has nothing of it yet")
        assertEquals(1, storage.tasks.state.first().tasks.size)
        SyncEngine({ FakeSyncServer() }, storage.sync, logger).sync("me")
        assertTrue(eraser.eraseTasks(false))
        assertTrue(eraser.disconnect())

        assertEquals(emptyList(), store.saved)
        assertEquals(emptyList(), database.syncDao().inbox())
        assertEquals(emptyList(), storage.tasks.state.first().tasks)
    }

    @Test
    fun oneItemWithoutAnAnswerDoesNotStopTheOthers() = runTest {
        for (problem in listOf(ConnectProblem.NOT_ALLOWED, ConnectProblem.DOWN)) {
            val device = connected(1, 2, 3)
            jira.open = emptyList()
            jira.outcome = Outcome.NotMine
            jira.problemOf = mapOf(exampleItem(3).id to problem)
            device.look()

            assertEquals(listOf("PLAT-3"), waiting())
            assertEquals(ConnectProblem.SOME_ITEMS, device.state().problem)
            assertTrue(logger.entries.any { "PROBLEM=$problem" in it.text })

            jira.problemOf = emptyMap()
            device.look()
            assertEquals(emptyList(), waiting())
            assertNull(device.state().problem)
        }
    }

    @Test
    fun aServiceThatAnswersNobodyIsNotAskedForEachItem() = runTest {
        val device = connected(1, 2, 3)
        jira.open = emptyList()
        jira.outcome = Outcome.NotMine
        jira.problemOf = mapOf(exampleItem(3).id to ConnectProblem.BUSY)
        device.look()
        assertEquals(ConnectProblem.BUSY, device.state().problem)
    }

    @Test
    fun aTaskThatWasDoneInTimeIsNotLateBecauseOfTheLook() = runTest {
        val device = connected(1)
        val task = device.take()
        val yesterday = device.quests.today().minus(1, DateTimeUnit.DAY)
        device.quests.send(Command.Edit(task) { it.copy(dueDate = yesterday) })

        jira.open = emptyList()
        jira.outcome = Outcome.Done(clock.now() - 1.days)
        device.look()

        val done = assertIs<TaskStatus.Done>(statusOf(task))
        assertEquals(TaskOutcome.ON_TIME, done.outcome)
    }

    @Test
    fun itemsWithTheNamesOfAnOlderAppKeepWhatTheUserDid() = runTest {
        val device = connected(1, 2, 3)
        inbox.dismiss(exampleItem(3).id, clock.now())
        inbox.taken(exampleItem(2).id, TaskId("made-of-2"), clock.now())
        assertEquals(listOf("PLAT-2", "PLAT-1"), waiting(), "The task isn't there yet")
        device.quests.send(
            Command.Add(NewTask(TaskDetails("Item 2"), null, id = TaskId("made-of-2")))
        )
        assertEquals(listOf("PLAT-1"), waiting())

        jira.renewedAccount = "cloud"
        jira.oldNames = OldNames("me") { InboxItemId("cloud-${it.value}") }
        val renamed = { number: Int ->
            exampleItem(number, account = "cloud").copy(id = InboxItemId("cloud-jira:$number"))
        }
        jira.open = listOf(renamed(1), renamed(2), renamed(3))
        repeat(2) {
            device.look()
            assertEquals("cloud", store.saved.single().account)
            assertEquals(listOf(renamed(1)), inbox.waiting.first())
        }

        // An older app on another device brings the old names back.
        inbox.found(listOf(exampleItem(1), exampleItem(3)), clock.now())
        inbox.dismiss(exampleItem(1).id, clock.now())
        device.look()
        assertEquals(emptyList(), waiting())

        jira.open = emptyList()
        jira.outcome = Outcome.Done()
        device.look()
        assertIs<TaskStatus.Done>(statusOf(TaskId("made-of-2")))
    }

    @Test
    fun aStoreThatDoesNotOpenLosesNoToken() = runTest {
        connected(1)
        val saved = store.saved
        store.isLocked = true
        val device = Device(backgroundScope)
        device.look()
        assertEquals(ConnectionState(InboxSource.JIRA), device.state())
        assertEquals(
            ConnectProblem.NOT_SAVED,
            device.connections.connect(InboxSource.GITHUB, LOGIN)
        )
        assertEquals(saved, store.saved)

        store.isLocked = false
        device.connections.refresh()
        assertEquals("Asha", device.state().name)
    }

    @Test
    fun theTokensGoEvenWhenNobodyCanReadThem() = runTest {
        connected(1)
        store.isLocked = true
        val device = Device(backgroundScope)
        assertNull(device.connections.disconnectAll())
        assertEquals(emptyList(), store.saved)
    }

    @Test
    fun aTokenThatStaysIsNotCalledRemoved() = runTest {
        val device = connected(1)
        store.isBroken = true
        assertEquals(ConnectProblem.NOT_SAVED, device.connections.disconnect(InboxSource.JIRA))
        assertEquals(
            ConnectionState(InboxSource.JIRA, "Asha", ConnectProblem.NOT_SAVED),
            device.state()
        )
        assertFalse(DeviceEraser(device.connections, storage).disconnect())
    }

    @Test
    fun nobodyIsConnectedAfterACancel() = runTest {
        val device = Device(backgroundScope)
        jira.answer = CompletableDeferred()
        val connecting = launch { device.connections.connect(InboxSource.JIRA, LOGIN) }
        runCurrent()
        connecting.cancel()
        jira.answer?.complete(Unit)
        runCurrent()
        assertEquals(emptyList(), store.saved)
    }

    @Test
    fun aDatabaseThatRefusesIsAProblemAndNoCrash() = runTest {
        val broken = object : InboxRepository by inbox {
            override val waiting = flow<List<InboxItem>> { error("disk is full") }
        }
        val quests = testQuests(storage.tasks, backgroundScope, clock)
        val connections =
            Connections(listOf(jira), store, broken, quests, backgroundScope, logger, clock, time)
        assertNull(connections.connect(InboxSource.JIRA, LOGIN))

        assertEquals(ConnectProblem.OTHER, connections.disconnect(InboxSource.JIRA))
        assertEquals("me", store.saved.single().account)
        assertEquals(
            ConnectProblem.OTHER,
            connections.connect(InboxSource.JIRA, Login(Secret("somebody else")))
        )
        assertEquals("me", store.saved.single().account)
    }

    @Test
    fun aLookWithoutANetworkIsTriedAgainSoon() = runTest {
        val device = connected(1)
        jira.problem = ConnectProblem.OFFLINE
        device.look()
        val looks = jira.looks
        jira.problem = null
        device.connections.refresh()
        assertEquals(looks + 1, jira.looks)

        jira.problem = ConnectProblem.OFFLINE
        time += 2.minutes
        backgroundScope.launch { device.connections.follow() }
        runCurrent()
        assertEquals(looks + 2, jira.looks)
        advanceTimeBy(61.seconds)
        assertEquals(looks + 3, jira.looks)
    }

    @Test
    fun aTextFromOutsideIsCleanedAndKeepsItsFirstDay() = runTest {
        val device = connected()
        jira.open = listOf(exampleItem(1, "Pay\u0007 the\u0000 bill", tags = listOf("Bu\u0000g")))
        device.look()
        val item = inbox.waiting.first().single()
        assertEquals("Pay the bill", item.title)
        assertEquals(listOf("Bug"), item.tags)

        jira.open = listOf(exampleItem(1).copy(createdAt = NOON))
        device.look()
        assertEquals(item.createdAt, inbox.waiting.first().single().createdAt)
    }
}
