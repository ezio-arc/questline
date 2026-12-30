package io.github.ezio4518.questline.feature.components

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.KeyInjectionScope
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.unit.dp
import io.github.ezio4518.questline.core.model.Outcome
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.model.Tier
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalTestApi::class)
class RowKeysTest {
    private var tasks by mutableStateOf(
        List(30) { TaskRowState(TaskId("task $it"), "task $it", Tier.SIDE) }
    )
    private var typed by mutableStateOf("")
    private val actions = mutableListOf<TaskAction>()

    @Test
    fun aHeldKeyActsOnce() = runComposeUiTest {
        showRows()
        press { pressKey(Key.DirectionDown) }
        press {
            keyDown(Key.Spacebar)
            advanceEventTime(2_000)
            keyUp(Key.Spacebar)
        }
        assertActions(done(0))

        press { pressKey(Key.Spacebar) }
        assertActions(done(0), done(1))
    }

    @Test
    fun aFieldInTheListKeepsItsKeysUntilEscape() = runComposeUiTest {
        showRows()
        press { pressKey(Key.DirectionDown) }
        onNodeWithTag(FIELD).performMouseInput { click() }
        press { pressKey(Key.Spacebar) }
        press { pressKey(Key.Enter) }
        press { pressAltRight() }
        assertActions()

        press { pressKey(Key.Escape) }
        press { pressKey(Key.Spacebar) }
        assertActions(done(0))
    }

    @Test
    fun upWithoutACursorScrollsToTheLastRow() = runComposeUiTest {
        showRows()
        press { pressKey(Key.DirectionUp) }
        onNode(hasText("task 29")).assertIsDisplayed()
    }

    @Test
    fun aMovedRowStaysInSight() = runComposeUiTest {
        showRows()
        repeat(LAST_IN_SIGHT + 1) { press { pressKey(Key.DirectionDown) } }
        press { withKeyDown(Key.AltLeft) { pressKey(Key.DirectionDown) } }
        assertEquals(LAST_IN_SIGHT + 1, tasks.indexOfFirst { it.title == "task $LAST_IN_SIGHT" })
        val row = onNode(hasText("task $LAST_IN_SIGHT")).fetchSemanticsNode()
        assertEquals(row.size.height.toFloat(), row.boundsInRoot.height, "all of it is in sight")
    }

    @Test
    fun otherShortcutsAreNotForTheRows() = runComposeUiTest {
        showRows()
        press { pressKey(Key.DirectionDown) }
        for (other in listOf(Key.MetaLeft, Key.CtrlLeft, Key.ShiftLeft)) {
            press { withKeyDown(other) { pressAltRight() } }
        }
        press { withKeyDown(Key.AltLeft) { pressKey(Key.Spacebar) } }
        assertActions()
    }

    @Test
    fun onlyAltAndRightTogetherPush() = runComposeUiTest {
        showRows()
        press { pressKey(Key.DirectionDown) }
        press { pressKey(Key.DirectionRight) }
        assertActions()

        press { pressKey(Key.Escape) }
        press { pressAltRight() }
        assertActions(TaskAction.Push(tasks.first().id))
    }

    @Test
    fun theKeysGoOnFromTheRowThatWasClicked() = runComposeUiTest {
        showRows()
        press { pressKey(Key.DirectionDown) }
        onNode(hasText("task 3")).performMouseInput { click() }
        press { pressKey(Key.Spacebar) }
        assertActions(TaskAction.Open(TaskId("task 3")), done(3))
    }

    private fun assertActions(vararg expected: TaskAction) =
        assertEquals(expected.toList(), actions.toList())

    private fun KeyInjectionScope.pressAltRight() =
        withKeyDown(Key.AltLeft) { pressKey(Key.DirectionRight) }

    private fun done(index: Int) = TaskAction.ChangeDone(TaskId("task $index"), true)

    private fun act(action: TaskAction) {
        actions += action
        val task = tasks.first { it.id == action.id }
        val rest = tasks - task
        when (action) {
            is TaskAction.ChangeDone ->
                tasks = rest + task.copy(outcome = Outcome.ON_TIME, place = Place.DONE)

            is TaskAction.Move -> {
                val at = rest.indexOfFirst { it.id == action.below } + 1
                tasks = rest.take(at) + task + rest.drop(at)
            }

            else -> Unit
        }
    }

    private fun ComposeUiTest.showRows() = setContent {
        QuestlineTheme(dark = true) {
            RowCursorHost(hasKeyboard = true, isAsked = false) {
                val list = rememberLazyListState()
                val scope = rememberCoroutineScope()
                val save = { action: TaskAction ->
                    scope.launch {
                        delay(SAVING_MS)
                        act(action)
                    }
                    Unit
                }
                RowKeys(tasks, list, save, Modifier.size(400.dp, 400.dp)) {
                    LazyColumn(state = list) {
                        item {
                            BasicTextField(typed, {
                                typed = it
                            }, Modifier.testTag(FIELD).height(40.dp))
                        }
                        taskRows(tasks, save)
                    }
                }
            }
        }
    }

    private fun ComposeUiTest.press(keys: KeyInjectionScope.() -> Unit) {
        onRoot().performKeyInput(keys)
        waitForSaving()
    }

    private fun ComposeUiTest.waitForSaving() {
        waitForIdle()
        mainClock.advanceTimeBy(2 * SAVING_MS)
        waitForIdle()
    }

    private companion object {
        const val FIELD = "field"
        const val SAVING_MS = 100L
        const val LAST_IN_SIGHT = 6
    }
}
