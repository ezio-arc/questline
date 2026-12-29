package io.github.ezio4518.questline.feature.settings

import io.github.ezio4518.questline.core.connect.ConnectProblem
import io.github.ezio4518.questline.core.connect.Login
import io.github.ezio4518.questline.core.connect.Secret
import io.github.ezio4518.questline.core.data.ConnectionState
import io.github.ezio4518.questline.core.data.Connections
import io.github.ezio4518.questline.core.model.InboxSource
import io.github.ezio4518.questline.core.testing.FakeClock
import io.github.ezio4518.questline.core.testing.FakeConnector
import io.github.ezio4518.questline.core.testing.InMemoryConnectionStore
import io.github.ezio4518.questline.core.testing.InMemoryInboxRepository
import io.github.ezio4518.questline.core.testing.InMemoryTaskRepository
import io.github.ezio4518.questline.core.testing.RecordingLogger
import io.github.ezio4518.questline.core.testing.testQuests
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class ConnectionsViewModelTest {
    private val main = StandardTestDispatcher()
    private val jira = FakeConnector()
    private val clock = FakeClock(Instant.parse("2026-12-24T10:00:00Z"))
    private val login = Login(Secret("me"))
    private val store = InMemoryConnectionStore()

    @BeforeTest
    fun setMain() = Dispatchers.setMain(main)

    @AfterTest
    fun resetMain() = Dispatchers.resetMain()

    private fun TestScope.viewModel(): ConnectionsViewModel {
        val connections = Connections(
            listOf(jira),
            store,
            InMemoryInboxRepository(),
            testQuests(InMemoryTaskRepository(), backgroundScope, clock),
            backgroundScope,
            RecordingLogger()
        )
        return ConnectionsViewModel(connections, main).also { model ->
            backgroundScope.launch { model.state.collect() }
            runCurrent()
        }
    }

    private val ConnectionsViewModel.now get() = assertNotNull(state.value)

    @Test
    fun theFormStaysOpenUntilTheLoginWorks() = runTest(main) {
        val model = viewModel()
        val none = ConnectionState(InboxSource.JIRA)
        assertEquals(ConnectionsState(listOf(none)), model.now)

        model.open(InboxSource.JIRA)
        jira.problem = ConnectProblem.WRONG_TOKEN
        model.connect(InboxSource.JIRA, login)
        runCurrent()
        assertEquals(
            ConnectionsState(
                listOf(none),
                open = InboxSource.JIRA,
                problem = ConnectProblem.WRONG_TOKEN
            ),
            model.now
        )

        jira.problem = null
        model.connect(InboxSource.JIRA, login)
        runCurrent()
        val asha = ConnectionState(InboxSource.JIRA, "Asha")
        assertEquals(ConnectionsState(listOf(asha)), model.now)

        store.isBroken = true
        model.disconnect(InboxSource.JIRA)
        runCurrent()
        val stays = asha.copy(problem = ConnectProblem.NOT_SAVED)
        assertEquals(ConnectionsState(listOf(stays)), model.now)

        store.isBroken = false
        model.disconnect(InboxSource.JIRA)
        runCurrent()
        assertEquals(ConnectionsState(listOf(none)), model.now)
    }

    @Test
    fun closingTheFormWhileItChecksConnectsNobody() = runTest(main) {
        val model = viewModel()
        jira.answer = CompletableDeferred()
        model.open(InboxSource.JIRA)
        model.connect(InboxSource.JIRA, login)
        runCurrent()

        model.close()
        jira.answer?.complete(Unit)
        runCurrent()

        assertEquals(emptyList(), store.saved)
        assertEquals(ConnectionsState(listOf(ConnectionState(InboxSource.JIRA))), model.now)
    }
}
