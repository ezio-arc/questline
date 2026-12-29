package io.github.ezio4518.questline.feature.panel

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.lifecycle.SavedStateHandle
import io.github.ezio4518.questline.core.data.Surface
import io.github.ezio4518.questline.core.model.CalendarSnapshot
import io.github.ezio4518.questline.core.model.PanelSide
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.rules.Command
import io.github.ezio4518.questline.core.rules.NewTask
import io.github.ezio4518.questline.core.rules.TaskDetails
import io.github.ezio4518.questline.core.testing.FakeClock
import io.github.ezio4518.questline.core.testing.InMemoryTaskRepository
import io.github.ezio4518.questline.core.testing.testQuests
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import io.github.ezio4518.questline.feature.prompts.PromptsViewModel
import io.github.ezio4518.questline.feature.today.TodayViewModel
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate

private const val LINK = "https://a.example/x"

/** A link in a title opens the page, and not the task. */
@OptIn(ExperimentalTestApi::class, ExperimentalCoroutinesApi::class)
class PanelLinksTest {
    private val worker = UnconfinedTestDispatcher()
    private val scope = CoroutineScope(worker)
    private val clock = FakeClock(Instant.parse("2026-12-24T10:00:00Z"))
    private val quests = testQuests(InMemoryTaskRepository(), scope, clock)
    private val panel = PanelState(onShownChange = {}, onOpen = {})
    private val opened = mutableListOf<String>()
    private val tasks = mutableListOf<TaskId?>()

    private val today by lazy {
        TodayViewModel(quests, flowOf(CalendarSnapshot.Off), Surface.PANEL, worker)
    }
    private val prompts by lazy {
        PromptsViewModel(quests, SavedStateHandle(), Surface.PANEL, worker)
    }

    @BeforeTest
    fun setMain() = Dispatchers.setMain(worker)

    @AfterTest
    fun resetMain() {
        scope.cancel()
        Dispatchers.resetMain()
    }

    private fun tapTheLinkIn(content: @Composable () -> Unit) = runComposeUiTest {
        val task = NewTask(TaskDetails(LINK), plannedDate = LocalDate(2026, 12, 24))
        scope.launch { quests.send(Command.Add(task), Surface.PANEL) }
        panel.open()
        setContent { QuestlineTheme(dark = true, content = content) }
        waitForIdle()
        onNode(hasText(LINK), useUnmergedTree = true)
            .performTouchInput { click(centerLeft.copy(x = 20f)) }
        waitForIdle()
        assertEquals(listOf(LINK), opened)
        assertEquals(emptyList(), tasks)
    }

    @Test
    fun inTheNotchOfAMac() = tapTheLinkIn {
        NotchRoute(
            state = panel,
            place = NotchPlace(notch = null),
            todayViewModel = today,
            promptsViewModel = prompts,
            showsDay = true,
            onAppOpen = { tasks += it },
            onEarsChange = {},
            onBusyChange = {},
            onClose = {},
            onEventOpen = {},
            onLinkOpen = { opened += it }
        )
    }

    @Test
    fun inTheEdgePanelOfAPhone() = tapTheLinkIn {
        PanelRoute(
            state = panel,
            side = PanelSide.RIGHT,
            todayViewModel = today,
            promptsViewModel = prompts,
            onAppOpen = { tasks += it },
            onEventOpen = {},
            onLinkOpen = { opened += it }
        )
    }
}
