package io.github.ezio4518.questline.feature.inbox

import io.github.ezio4518.questline.core.connect.Login
import io.github.ezio4518.questline.core.connect.Secret
import io.github.ezio4518.questline.core.data.Connections
import io.github.ezio4518.questline.core.model.InboxSource
import io.github.ezio4518.questline.core.model.Task
import io.github.ezio4518.questline.core.testing.FakeClock
import io.github.ezio4518.questline.core.testing.FakeConnector
import io.github.ezio4518.questline.core.testing.InMemoryConnectionStore
import io.github.ezio4518.questline.core.testing.InMemoryInboxRepository
import io.github.ezio4518.questline.core.testing.InMemoryTaskRepository
import io.github.ezio4518.questline.core.testing.RecordingLogger
import io.github.ezio4518.questline.core.testing.exampleItem
import io.github.ezio4518.questline.core.testing.testQuests
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class InboxViewModelTest {
    private val main = StandardTestDispatcher()
    private val clock = FakeClock(Instant.parse("2026-12-24T10:00:00Z"))
    private val tasks = InMemoryTaskRepository()
    private val inbox = InMemoryInboxRepository()
    private val jira = FakeConnector()

    @BeforeTest
    fun setMain() = Dispatchers.setMain(main)

    @AfterTest
    fun resetMain() = Dispatchers.resetMain()

    private suspend fun TestScope.viewModel(): InboxViewModel {
        val quests = testQuests(tasks, backgroundScope, clock)
        val connections = Connections(
            listOf(jira),
            InMemoryConnectionStore(),
            inbox,
            quests,
            backgroundScope,
            RecordingLogger(),
            clock
        )
        connections.connect(InboxSource.JIRA, Login(Secret("me")))
        return InboxViewModel(inbox, connections, quests, clock, main).also { model ->
            backgroundScope.launch { model.state.collect() }
            runCurrent()
        }
    }

    private val InboxViewModel.now get() = assertNotNull(state.value)

    private suspend fun saved(): List<Task> = tasks.state.first().tasks

    @Test
    fun anItemBecomesOneTaskHoweverOftenItIsTapped() = runTest(main) {
        jira.open = listOf(exampleItem(1, "Fix the export"), exampleItem(2, "x".repeat(200)))
        val model = viewModel()
        assertTrue(model.now.isConnected)
        val (long, short) = model.now.items

        repeat(3) { model.planToday(short.id) }
        model.keepInVault(short.id)
        model.keepInVault(long.id)
        runCurrent()

        assertEquals(emptyList(), model.now.items)
        val (today, vault) = saved().sortedBy { it.title }
        assertEquals("PLAT-1 Fix the export", today.title)
        assertEquals("Bug · To Do · High\nhttps://example.com/1", today.notes)
        assertEquals(LocalDate(2026, 12, 24), today.plannedDate)
        assertEquals(Task.MAX_TITLE_LENGTH, vault.title.length)
        assertNull(vault.plannedDate)
    }

    @Test
    fun aDismissCanBeTakenBack() = runTest(main) {
        jira.open = listOf(exampleItem(1), exampleItem(2))
        val model = viewModel()
        val item = model.now.items.first()

        model.dismiss(item.id)
        runCurrent()
        assertFalse(item in model.now.items)

        model.restore(item.id)
        runCurrent()
        assertTrue(item in model.now.items)
        assertEquals(emptyList(), saved())
    }

    @Test
    fun aLongTitleIsNotCutInsideAnEmoji() {
        val before = "x".repeat(Task.MAX_TITLE_LENGTH - "PLAT-1 ".length - 1)
        val title = exampleItem(1, "$before\uD83D\uDE80").toNewTask(date = null).details.title
        assertEquals(Task.MAX_TITLE_LENGTH - 1, title.length)
        assertFalse(title.last().isSurrogate())
    }

    @Test
    fun theItemKnowsItsTaskBeforeThereIsOne() = runTest(main) {
        jira.open = listOf(exampleItem(1))
        val model = viewModel()
        tasks.beforeSaving = { error("the app is closed") }
        model.planToday(model.now.items.single().id)
        runCurrent()
        assertEquals(emptyList(), saved())
        assertNotNull(inbox.followed(InboxSource.JIRA, "me").single().taskId)
    }

    @Test
    fun aPullRequestIsShownWithItsNumber() {
        val pull = exampleItem(1).copy(key = "acme/app#12")
        assertEquals("#12", pull.toRowState().key)
    }
}
