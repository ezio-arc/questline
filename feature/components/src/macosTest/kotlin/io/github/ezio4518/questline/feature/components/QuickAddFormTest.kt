package io.github.ezio4518.questline.feature.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runComposeUiTest
import io.github.ezio4518.questline.core.model.Area
import io.github.ezio4518.questline.core.rules.AppDay
import io.github.ezio4518.questline.core.rules.QuickAdd
import io.github.ezio4518.questline.core.words.text
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

@OptIn(ExperimentalTestApi::class)
class QuickAddFormTest {
    private val added = mutableListOf<QuickAdd>()

    @Test
    fun enterAddsTheTaskAlsoAfterAClickOnAnArea() = runComposeUiTest {
        showForm(QuickAddInput("call mum"))
        val field = onNode(hasSetTextAction())
        field.performMouseInput { click() }

        onNode(hasText(Area.PERSONAL.text)).performMouseInput { click() }
        waitForIdle()
        field.assertIsFocused()
        field.performKeyInput { pressKey(Key.Enter) }

        assertEquals(listOf<Area?>(Area.PERSONAL), added.map { it.area })
    }

    private fun ComposeUiTest.showForm(start: QuickAddInput) {
        var input by mutableStateOf(start)
        setContent {
            QuestlineTheme(dark = true) {
                QuickAddForm(
                    input = input,
                    today = AppDay(LocalDate(2026, 12, 24), startsAt = LocalTime(4, 0)),
                    onInputChange = { input = it },
                    onAdd = { added += it },
                    onCancel = {}
                )
            }
        }
        waitForIdle()
    }
}
