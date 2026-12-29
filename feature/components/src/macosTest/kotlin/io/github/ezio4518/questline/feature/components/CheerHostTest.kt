package io.github.ezio4518.questline.feature.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import io.github.ezio4518.questline.core.model.Outcome
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.model.Tier
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.MutableSharedFlow

@OptIn(ExperimentalTestApi::class)
class CheerHostTest {
    private val cheers = MutableSharedFlow<Cheer>(extraBufferCapacity = 2)
    private var shown: Cheers? = null

    @Test
    fun eachTickHasItsConfettiAtItsOwnCheckbox() = runComposeUiTest {
        showRows()
        tick("Gym")
        tick("Taxes")

        cheers.tryEmit(Cheer(TaskId("Gym"), Outcome.ON_TIME))
        cheers.tryEmit(Cheer(TaskId("Taxes"), Outcome.ON_TIME))
        mainClock.advanceTimeByFrame()

        val (gym, taxes) = assertNotNull(shown).bursts.map { assertNotNull(it.origin) }
        assertEquals(gym.x, taxes.x)
        assertTrue(gym.y < taxes.y)
    }

    @Test
    fun aTaskThatIsFinishedWithoutARowIsCelebratedToo() = runComposeUiTest {
        showRows()

        cheers.tryEmit(Cheer(TaskId("from its details"), Outcome.EARLY))
        mainClock.advanceTimeByFrame()

        assertEquals(1, assertNotNull(shown).bursts.size)
    }

    private fun ComposeUiTest.showRows() {
        setContent {
            QuestlineTheme(dark = true) {
                CheerHost(cheers, Modifier.fillMaxSize()) {
                    shown = LocalCheers.current
                    Column {
                        for (title in listOf("Gym", "Taxes")) {
                            TaskRow(TaskRowState(TaskId(title), title, Tier.SIDE), onAction = {})
                        }
                    }
                }
            }
        }
        waitForIdle()
        mainClock.autoAdvance = false
    }

    private fun ComposeUiTest.tick(title: String) {
        onNode(hasText(title)).performTouchInput { click(Offset(CHECKBOX, centerY)) }
        mainClock.advanceTimeByFrame()
    }

    private companion object {
        const val CHECKBOX = 20f
    }
}
