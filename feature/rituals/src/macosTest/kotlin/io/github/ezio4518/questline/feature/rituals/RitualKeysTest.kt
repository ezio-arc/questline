package io.github.ezio4518.questline.feature.rituals

import androidx.compose.runtime.Composable
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runComposeUiTest
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.model.Tier
import io.github.ezio4518.questline.core.rules.AppDay
import io.github.ezio4518.questline.feature.components.MeetingActions
import io.github.ezio4518.questline.feature.components.RowCursorHost
import io.github.ezio4518.questline.feature.components.Section
import io.github.ezio4518.questline.feature.components.TaskAction
import io.github.ezio4518.questline.feature.components.TaskRowState
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/** The arrows go through the tasks, and Space ticks one. */
@OptIn(ExperimentalTestApi::class)
class RitualKeysTest {
    private val today = LocalDate(2026, 12, 24)
    private val gym = TaskRowState(TaskId("gym"), "Gym", Tier.MAIN)
    private val taxes = TaskRowState(TaskId("taxes"), "File taxes", Tier.SIDE)
    private val actions = mutableListOf<TaskAction>()

    private fun ComposeUiTest.tickTheSecondOf(screen: @Composable () -> Unit) {
        setContent {
            QuestlineTheme { RowCursorHost(hasKeyboard = true, isAsked = false) { screen() } }
        }
        waitForIdle()
        for (key in listOf(Key.DirectionDown, Key.DirectionDown, Key.Spacebar)) {
            onRoot().performKeyInput { pressKey(key) }
            waitForIdle()
        }
        assertEquals(listOf<TaskAction>(TaskAction.ChangeDone(taxes.id, done = true)), actions)
    }

    @Test
    fun lockIn() = runComposeUiTest {
        val tiers = listOf(Section(Tier.MAIN, listOf(gym)), Section(Tier.SIDE, listOf(taxes)))
        tickTheSecondOf {
            LockInScreen(
                state = LockInState(
                    AppDay(today, startsAt = LocalTime(4, 0)),
                    carried = emptyList(),
                    tiers,
                    plannedMin = 0
                ),
                onAction = actions::add,
                onAdd = { _, _ -> },
                onKeep = {},
                onFinish = {},
                onClose = {},
                meetingActions = MeetingActions(),
                onCalendarFix = {}
            )
        }
    }

    @Test
    fun wrapUp() = runComposeUiTest {
        tickTheSecondOf {
            WrapUpScreen(
                state = WrapUpState(today, done = emptyList(), listOf(gym), listOf(taxes)),
                onAction = actions::add,
                onFinish = {},
                onClose = {}
            )
        }
    }

    @Test
    fun catchUp() = runComposeUiTest {
        tickTheSecondOf {
            CatchUpScreen(
                state = CatchUpState(today, listOf(Section(today, listOf(gym, taxes)))),
                onAction = actions::add,
                onMoveAll = {},
                onVaultAll = {},
                onClose = {}
            )
        }
    }
}
