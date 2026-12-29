package io.github.ezio4518.questline.core.data

import androidx.room3.Room
import io.github.ezio4518.questline.core.connect.ConnectProblem
import io.github.ezio4518.questline.core.connect.Login
import io.github.ezio4518.questline.core.connect.Outcome
import io.github.ezio4518.questline.core.connect.Secret
import io.github.ezio4518.questline.core.model.InboxSource
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.model.TaskStatus
import io.github.ezio4518.questline.core.rules.Command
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
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlin.time.TestTimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

private val NOON = Instant.parse("2026-12-24T12:00:00Z")
private val LOGIN = Login(Secret("me"))

/** Connections with the real database, and a service that answers as the test wants. */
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
        jira.outcome = Outcome.DONE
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
        jira.outcome = Outcome.UNKNOWN
        device.look()
        assertEquals(listOf("PLAT-1"), waiting())

        jira.outcome = Outcome.STILL_OPEN
        device.look()
        assertEquals(listOf("PLAT-1"), waiting())

        jira.outcome = Outcome.DONE
        jira.problem = ConnectProblem.WRONG_TOKEN
        device.look()
        assertEquals(listOf("PLAT-1"), waiting())
        assertEquals(ConnectProblem.WRONG_TOKEN, device.state().problem)

        // Somebody else does it now.
        jira.problem = null
        jira.outcome = Outcome.NOT_MINE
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
        jira.outcome = Outcome.NOT_MINE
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
        jira.outcome = Outcome.DONE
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

        assertFalse(eraser.eraseTasks(), "The server has nothing of it yet")
        assertEquals(1, storage.tasks.state.first().tasks.size)
        SyncEngine({ FakeSyncServer() }, storage.sync, logger).sync("me")
        assertTrue(eraser.eraseTasks())
        eraser.disconnect()

        assertEquals(emptyList(), store.saved)
        assertEquals(emptyList(), database.syncDao().inbox())
        assertEquals(emptyList(), storage.tasks.state.first().tasks)
    }
}
