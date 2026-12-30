package io.github.ezio4518.questline.feature.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.KeyInjectionScope
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import io.github.ezio4518.questline.core.model.Area
import io.github.ezio4518.questline.core.rules.AppDay
import io.github.ezio4518.questline.core.rules.QuickAdd
import io.github.ezio4518.questline.core.words.DetailsTexts
import io.github.ezio4518.questline.core.words.GenZWords
import io.github.ezio4518.questline.core.words.text
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

@OptIn(ExperimentalTestApi::class)
class QuickAddFormTest {
    private var input by mutableStateOf(QuickAddInput("Call mum"))
    private var registry by mutableStateOf<SaveableStateRegistry?>(
        SaveableStateRegistry(null) {
            true
        }
    )
    private var height by mutableStateOf(600.dp)
    private val added = mutableListOf<QuickAdd>()

    private val title = hasSetTextAction() and hasText("Call mum")
    private val notes = hasSetTextAction() and hasText(DetailsTexts.NOTES)

    @Test
    fun theNotesKeepTheKeyboardWhenThePhoneIsTurned() = runComposeUiTest {
        show()
        onNode(title).assertIsFocused()
        turn()
        onNode(title).assertIsFocused()

        onNode(hasText(DetailsTexts.ADD_NOTES)).performClick()
        waitForIdle()
        onNode(notes).assertIsFocused()
        turn()
        onNode(notes).assertIsFocused()

        onNode(title).performClick()
        turn()
        onNode(title).assertIsFocused()
    }

    @Test
    fun tabGoesOnToTheNotesAndCommandEnterAdds() = runComposeUiTest {
        show()
        press { pressKey(Key.Tab) }
        onNode(notes).assertIsFocused()
        assertEquals("Call mum", input.text)

        onNode(title).performClick()
        press { pressKey(Key.Tab) }
        onNode(notes).assertIsFocused()

        press { pressKey(Key.Enter) }
        assertTrue(added.isEmpty())
        input = input.withNotes("About Friday")
        press { withKeyDown(Key.MetaLeft) { pressKey(Key.Enter) } }
        assertEquals(listOf<String?>("About Friday"), added.map { it.notes })
    }

    @Test
    fun enterAddsTheTaskAlsoAfterAClickOnAnArea() = runComposeUiTest {
        show()
        onNode(title).performMouseInput { click() }
        onNode(hasText(Area.PERSONAL.text)).performMouseInput { click() }
        waitForIdle()
        onNode(title).assertIsFocused()
        press { pressKey(Key.Enter) }
        assertEquals(listOf<Area?>(Area.PERSONAL), added.map { it.area })
    }

    @Test
    fun aLetterThatIsDeletedAtOnceStaysAway() = runComposeUiTest {
        input = input.withNotes("Notes")
        show()
        for ((field, before) in listOf(title to "Call mum", notes to "Notes")) {
            // Compose itself leaves out a change back to the same text with the same cursor.
            onNode(field).performTextInputSelection(TextRange.Zero)
            waitForIdle()
            runOnUiThread { onNode(field).typeAtOnce(before + "a", before) }
            waitForIdle()
        }
        assertEquals(QuickAddInput("Call mum", notes = "Notes"), input)
    }

    @Test
    fun theFieldHasRoomAboveTheKeyboardOfAPhoneHeldSideways() = runComposeUiTest {
        show()
        // The keyboard comes up.
        height = 90.dp
        waitForIdle()
        val field = onNode(title).fetchSemanticsNode()
        assertEquals(field.size.height.toFloat(), field.boundsInRoot.height, "all is in sight")
        onNode(hasText(GenZWords.add)).performScrollTo().assertIsDisplayed()
    }

    private fun SemanticsNodeInteraction.typeAtOnce(vararg texts: String) {
        val set = fetchSemanticsNode().config[SemanticsActions.SetText].action!!
        texts.forEach { set(AnnotatedString(it)) }
    }

    private fun ComposeUiTest.press(keys: KeyInjectionScope.() -> Unit) {
        onRoot().performKeyInput(keys)
        waitForIdle()
    }

    private fun ComposeUiTest.turn() {
        val saved = registry?.performSave()
        registry = null
        waitForIdle()
        registry = SaveableStateRegistry(saved) { true }
        waitForIdle()
    }

    private fun ComposeUiTest.show() = setContent {
        QuestlineTheme(dark = true, words = GenZWords) {
            registry?.let {
                CompositionLocalProvider(LocalSaveableStateRegistry provides it) {
                    Box(Modifier.height(height)) {
                        QuickAddForm(
                            input = input,
                            today = AppDay(LocalDate(2026, 12, 24), startsAt = LocalTime(4, 0)),
                            onInputChange = { input = it },
                            onAdd = { added += it },
                            onCancel = {},
                            takesKeyboard = true
                        )
                    }
                }
            }
        }
    }
}
