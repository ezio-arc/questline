package io.github.ezio4518.questline.feature.components

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import io.github.ezio4518.questline.core.rules.AppDay
import io.github.ezio4518.questline.core.words.GenZWords
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

@OptIn(ExperimentalTestApi::class)
class QuickAdderTest {
    private val added = mutableListOf<String>()
    private var isBroken = false

    @Test
    fun theTextIsStillThereWhenNothingWasSaved() = runComposeUiTest {
        isBroken = true
        add("Call the bank")

        onNode(hasSetTextAction() and hasText("Call the bank")).assertIsDisplayed()

        isBroken = false
        onNode(hasText(GenZWords.add)).performClick()
        waitForIdle()
        assertEquals(listOf("Call the bank", "Call the bank"), added)
        onNode(hasSetTextAction()).assertDoesNotExist()
    }

    @Test
    fun theNextTaskStartsEmpty() = runComposeUiTest {
        add("Call the bank")
        open()
        onNode(hasSetTextAction() and hasText("Call the bank")).assertDoesNotExist()
    }

    @Test
    fun aTapBesideTheSheetKeepsWhatIsTypedAndCancelDropsIt() = runComposeUiTest {
        type("Call the bank")
        onNode(
            hasContentDescription("Close sheet")
        ).performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()
        onNode(hasSetTextAction()).assertDoesNotExist()

        open()
        onNode(hasSetTextAction() and hasText("Call the bank")).assertIsDisplayed()
        onNode(hasText(GenZWords.cancel)).performClick()
        waitForIdle()

        open()
        onNode(hasSetTextAction() and hasText("Call the bank")).assertDoesNotExist()
        assertEquals(emptyList(), added)
    }

    private fun ComposeUiTest.add(title: String) {
        type(title)
        onNode(hasText(GenZWords.add)).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.open() {
        onNode(hasText(GenZWords.addTask)).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.type(title: String) {
        setContent {
            QuestlineTheme(dark = true, words = GenZWords) {
                QuickAdder(
                    today = AppDay(LocalDate(2026, 12, 24), startsAt = LocalTime(4, 0)),
                    onAdd = { typed, onFail ->
                        added += typed.title
                        if (isBroken) onFail()
                    }
                )
            }
        }
        open()
        onNode(hasSetTextAction()).performTextInput(title)
    }
}
