package io.github.ezio4518.questline.feature.components

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.model.Tier
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalTestApi::class)
class SectionDragTest {
    private val side = listOf("Gym", "Taxes", "Cab").map { TaskRowState(TaskId(it), it, Tier.SIDE) }

    private var saved by mutableStateOf(
        listOf(Section(Tier.MAIN, emptyList()), Section(Tier.SIDE, side))
    )
    private val opened = mutableListOf<String>()
    private val order get() = saved.last().tasks.map { it.title }

    @Test
    fun theSecondDragOfATaskCountsToo() = runComposeUiTest {
        showList(onDrop = ::save)

        drag("Cab", rows = -2.5f)
        assertEquals(listOf("Cab", "Gym", "Taxes"), order)

        drag("Cab", rows = 2.5f)
        assertEquals(listOf("Gym", "Taxes", "Cab"), order)
    }

    @Test
    fun aRowGoesBackWhenNothingWasSaved() = runComposeUiTest {
        showList { _, _, _ -> true }
        val before = topOf("Cab")

        drag("Cab", rows = -2.5f)
        mainClock.advanceTimeBy(2_000)
        waitForIdle()

        assertEquals(before, topOf("Cab"))
    }

    @Test
    fun aHoldOnTheCheckboxOnlyLifts() = runComposeUiTest {
        val actions = mutableListOf<TaskAction>()
        showList({ actions += it }) { _, _, _ -> false }

        onNode(hasText("Gym")).performTouchInput {
            down(Offset(CHECKBOX, centerY))
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            up()
        }
        waitForIdle()

        assertEquals(0, actions.size)
    }

    @Test
    fun aHoldOnALinkOnlyLifts() = runComposeUiTest {
        val link = "https://a.example/x"
        saved = listOf(Section(Tier.SIDE, listOf(TaskRowState(TaskId("a"), link, Tier.SIDE))))
        showList { _, _, _ -> false }

        onNode(hasText(link)).performTouchInput {
            down(Offset(LINK, centerY))
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            up()
        }
        waitForIdle()
        assertEquals(emptyList(), opened)

        onNode(hasText(link)).performTouchInput { click(Offset(LINK, centerY)) }
        waitForIdle()
        assertEquals(listOf(link), opened)
    }

    @Test
    fun aSectionThatTheLastTaskLeavesKeepsNoRoomDuringTheDrag() = runComposeUiTest {
        saved = listOf(Section(Tier.MAIN, side.take(1)), Section(Tier.SIDE, side.drop(1)))
        showList(onDrop = ::save)

        onNode(hasText("Gym")).performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            repeat(STEPS) { moveBy(Offset(0f, 1.5f * height / STEPS)) }
        }
        waitForIdle()
        onNode(hasText("Nothing in MAIN")).assertDoesNotExist()

        onNode(hasText("Gym")).performTouchInput { up() }
        waitForIdle()
        onNode(hasText("Nothing in MAIN")).assertExists()
    }

    @Test
    fun aMouseDragsWithoutHolding() = runComposeUiTest {
        showList(hasKeyboard = true, onDrop = ::save)

        onNode(hasText("Cab")).performMouseInput {
            moveTo(center)
            press()
            repeat(STEPS) { moveBy(Offset(0f, -2.5f * height / STEPS)) }
            release()
        }
        waitForIdle()

        assertEquals(listOf("Cab", "Gym", "Taxes"), order)
    }

    @Test
    fun aRowThatIsDroppedAmongTheMeetingsOfADayIsOnThatDay() = runComposeUiTest {
        val meetings = List(6) { "Meeting $it" }
        saved = listOf(Section(Tier.MAIN, side), Section(Tier.SIDE, emptyList(), meetings))
        showList(onDrop = ::save)

        drag("Cab", rows = 2.5f)

        assertEquals(listOf("Cab"), order)
    }

    @Test
    fun aSyncDuringADragDoesNotTakeTheRowOutOfTheHand() = runComposeUiTest {
        showList(onDrop = ::save)
        hold("Cab", rows = -2.5f)

        val new = TaskRowState(TaskId("Rent"), "Rent", Tier.SIDE)
        saved = saved.map { if (it.key == Tier.SIDE) it.copy(tasks = it.tasks + new) else it }
        waitForIdle()
        letGo("Cab")

        assertEquals(listOf("Cab", "Gym", "Taxes", "Rent"), order)
        onNode(hasText("Rent")).assertExists()
    }

    @Test
    fun theSectionThatTheRowWouldGoToIsMarked() = runComposeUiTest {
        showList(onDrop = ::save)
        assertNull(shown.landing)

        hold("Cab", rows = -4f)
        assertEquals(Tier.MAIN, shown.landing)

        letGo("Cab")
        assertNull(shown.landing)
    }

    private lateinit var shown: SectionDrag<Tier>

    private fun ComposeUiTest.topOf(title: String) =
        onNode(hasText(title)).fetchSemanticsNode().boundsInRoot.top

    private fun save(task: TaskRowState, tier: Tier, below: TaskRowState?): Boolean {
        saved = saved.map { section ->
            val rest = section.tasks - task
            val at = rest.indexOf(below) + 1
            val isHere = section.key == tier
            section.copy(tasks = if (isHere) rest.take(at) + task + rest.drop(at) else rest)
        }
        return true
    }

    private fun ComposeUiTest.showList(
        onAction: (TaskAction) -> Unit = {},
        hasKeyboard: Boolean = false,
        onDrop: (TaskRowState, Tier, TaskRowState?) -> Boolean
    ) = setContent {
        WithLinks {
            RowCursorHost(hasKeyboard, isAsked = false) {
                val list = rememberLazyListState()
                val drag = rememberSectionDrag(saved, list, onDrop = onDrop)
                shown = drag
                LazyColumn(Modifier.fillMaxSize(), list) {
                    for (each in saved) {
                        section(
                            key = each.key,
                            drag = drag,
                            onAction = onAction,
                            heading = { (tier), modifier ->
                                Text(tier.name, modifier.height(48.dp))
                            },
                            empty = { Text("Nothing in ${each.key}", it) },
                            lineAbove = { Text(each.linesAbove[it], Modifier.height(48.dp)) }
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun WithLinks(content: @Composable () -> Unit) =
        QuestlineTheme(dark = true) { LinkOpener({ opened += it }, content) }

    private fun ComposeUiTest.drag(title: String, rows: Float) {
        hold(title, rows)
        letGo(title)
    }

    private fun ComposeUiTest.hold(title: String, rows: Float) {
        onNode(hasText(title)).performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            repeat(STEPS) { moveBy(Offset(0f, rows * height / STEPS)) }
        }
        waitForIdle()
    }

    private fun ComposeUiTest.letGo(title: String) {
        onNode(hasText(title)).performTouchInput { up() }
        waitForIdle()
    }

    private companion object {
        const val STEPS = 20
        const val CHECKBOX = 20f
        const val LINK = 80f
    }
}
