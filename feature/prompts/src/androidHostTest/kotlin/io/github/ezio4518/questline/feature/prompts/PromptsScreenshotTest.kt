package io.github.ezio4518.questline.feature.prompts

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.ide.common.rendering.api.SessionParams
import io.github.ezio4518.questline.core.data.Decision
import io.github.ezio4518.questline.core.model.Outcome
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.rules.Command
import io.github.ezio4518.questline.core.rules.State
import io.github.ezio4518.questline.core.words.ClassicWords
import io.github.ezio4518.questline.core.words.GenZWords
import io.github.ezio4518.questline.core.words.Words
import io.github.ezio4518.questline.core.words.wasPushed
import io.github.ezio4518.questline.feature.components.WhichOnesContent
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import kotlinx.datetime.LocalDate
import org.junit.Rule
import org.junit.Test

/** The questions, without the sheet around them, and the message bar. */
class PromptsScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_6A,
        renderingMode = SessionParams.RenderingMode.SHRINK
    )

    private fun shoot(
        words: Words = GenZWords,
        dark: Boolean = true,
        content: @Composable () -> Unit = { All() }
    ) = paparazzi.snapshot {
        QuestlineTheme(dark = dark, words = words) {
            Surface {
                Column {
                    content()
                    // The bar of the system takes this off the height, and would squeeze the text.
                    Spacer(Modifier.height(48.dp))
                }
            }
        }
    }

    @Composable
    private fun All() {
        FinalBossContent(FINAL_BOSS, onChoice = {})
        ConfirmPushContent("Finish Q4 planning doc", onPush = {}, onKeep = {})
        Messages()
    }

    @Composable
    private fun WhichOnes() =
        WhichOnesContent(GenZWords.delete, "Water the plants", onChoose = {}, onCancel = {})

    @Composable
    private fun Messages() {
        MessageBar(PUSHED, onUndo = {}, onTimeUp = {})
        MessageBar(FINISHED, onUndo = {}, onTimeUp = {})
    }

    @Test
    fun genZ() = shoot()

    @Test
    fun classic() = shoot(words = ClassicWords)

    @Test
    fun light() = shoot(dark = false)

    @Test
    fun whichOnes() = shoot { WhichOnes() }

    @Test
    fun whichOnesWithTheLargestFont() {
        paparazzi.unsafeUpdateConfig(LARGEST_FONT)
        shoot { WhichOnes() }
    }

    @Test
    fun largestFont() {
        paparazzi.unsafeUpdateConfig(LARGEST_FONT)
        shoot()
    }

    @Test
    fun messagesWithTheLargestFont() {
        paparazzi.unsafeUpdateConfig(LARGEST_FONT)
        shoot { Messages() }
    }

    private companion object {
        val LARGEST_FONT = DeviceConfig.PIXEL_6A.copy(screenHeight = 3600, fontScale = 2f)
        val FINAL_BOSS = Prompt.FinalBoss(
            id = TaskId("visa"),
            title = "Submit visa form",
            pushCount = 3,
            since = LocalDate(2026, 12, 21),
            today = LocalDate(2026, 12, 24)
        )
        val UNDO =
            Decision(Command.Complete(FINAL_BOSS.id), State(), emptyList(), FINAL_BOSS.today)
        val FINISHED = Message(UNDO, finished = "Submit visa form and pay the fee at the bank") {
            it.win(Outcome.ON_TIME, 1)
        }
        val PUSHED = Message(UNDO) { it.wasPushed(count = 2, isPromoted = true) }
    }
}
