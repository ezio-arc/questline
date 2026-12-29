package io.github.ezio4518.questline.feature.prompts

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import kotlin.test.Test
import kotlin.test.assertEquals

private const val A_MINUTE = 60_000L

@OptIn(ExperimentalTestApi::class)
class MessageBarTest {
    @Test
    fun theTimeStartsOnceNothingCoversTheBar() = runComposeUiTest {
        val message = Message(undo = null) { "Dropped" }
        val over = mutableListOf<Message>()
        var isCovered by mutableStateOf(true)
        setContent {
            QuestlineTheme {
                MessageBar(
                    message = message,
                    onUndo = {},
                    onTimeUp = over::add,
                    isCovered = isCovered
                )
            }
        }
        mainClock.advanceTimeBy(A_MINUTE)
        assertEquals(emptyList(), over)

        isCovered = false
        waitForIdle()
        mainClock.advanceTimeBy(A_MINUTE)
        assertEquals(listOf(message), over)
    }
}
