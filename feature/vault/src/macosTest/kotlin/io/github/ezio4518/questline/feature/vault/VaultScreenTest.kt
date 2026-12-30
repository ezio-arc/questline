package io.github.ezio4518.questline.feature.vault

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.KeyInjectionScope
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runComposeUiTest
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.model.Tier
import io.github.ezio4518.questline.core.rules.AppDay
import io.github.ezio4518.questline.core.words.GenZWords
import io.github.ezio4518.questline.feature.components.Place
import io.github.ezio4518.questline.feature.components.RowCursorHost
import io.github.ezio4518.questline.feature.components.TaskAction
import io.github.ezio4518.questline.feature.components.TaskRowState
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

@OptIn(ExperimentalTestApi::class)
class VaultScreenTest {
    private val actions = mutableListOf<TaskAction>()
    private val today = AppDay(LocalDate(2026, 12, 24), startsAt = LocalTime(4, 0))
    private val tasks = listOf("Learn Kannada", "Read about index funds").map {
        TaskRowState(TaskId(it), it, Tier.SIDE, place = Place.VAULT)
    }

    @Test
    fun typingInTheSearchDoesNothingToTheTaskAtTheCursor() = runComposeUiTest {
        show()
        press { pressKey(Key.DirectionDown) }
        onNode(hasSetTextAction()).performMouseInput { click() }

        press { pressKey(Key.Spacebar) }
        press { pressKey(Key.Enter) }
        assertEquals(emptyList<TaskAction>(), actions.toList())

        press { pressKey(Key.Escape) }
        press { pressKey(Key.Spacebar) }
        assertEquals(
            listOf<TaskAction>(TaskAction.ChangeDone(tasks.first().id, true)),
            actions.toList()
        )
    }

    @Test
    fun aSearchWithoutAHitSaysWhatItLookedFor() = runComposeUiTest {
        show()
        onNode(hasSetTextAction()).performTextInput("rent ")
        waitForIdle()
        onNode(hasText(GenZWords.nothingFound("rent"))).assertIsDisplayed()
    }

    private fun ComposeUiTest.show() {
        setContent {
            QuestlineTheme(dark = true, words = GenZWords) {
                RowCursorHost(hasKeyboard = true, isAsked = false) {
                    VaultScreen(
                        vault = VaultState(today, tasks),
                        onAction = { actions += it },
                        onAdd = { _, _ -> }
                    )
                }
            }
        }
        waitForIdle()
    }

    private fun ComposeUiTest.press(keys: KeyInjectionScope.() -> Unit) {
        onRoot().performKeyInput(keys)
        waitForIdle()
    }
}
