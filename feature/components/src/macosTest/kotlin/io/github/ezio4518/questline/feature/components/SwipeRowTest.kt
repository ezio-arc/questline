package io.github.ezio4518.questline.feature.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.model.Tier
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class SwipeRowTest {
    private val task = TaskRowState(TaskId("Gym"), "Gym", Tier.SIDE)
    private val actions = mutableListOf<TaskAction>()

    @Test
    fun aFarPullCounts() = runComposeUiTest {
        pull(part = 0.6f) { up() }
        assertEquals(1, actions.size)
    }

    @Test
    fun aShortPullIsNothing() = runComposeUiTest {
        pull(part = 0.2f) { up() }
        assertEquals(0, actions.size)
    }

    @Test
    fun aPullThatTheSystemTakesAwayIsNothing() = runComposeUiTest {
        pull(part = 0.6f) { cancel() }
        assertEquals(0, actions.size)
    }

    private fun ComposeUiTest.pull(part: Float, end: TouchInjectionScope.() -> Unit) {
        setContent { QuestlineTheme(dark = true) { TaskRow(task, onAction = { actions += it }) } }
        onNode(hasText("Gym")).performTouchInput {
            down(centerLeft + Offset(width / 10f, 0f))
            repeat(STEPS) { moveBy(Offset(part * width / STEPS, 0f)) }
            end()
        }
        waitForIdle()
    }

    private companion object {
        const val STEPS = 20
    }
}
