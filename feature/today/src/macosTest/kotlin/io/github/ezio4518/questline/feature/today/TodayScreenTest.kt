package io.github.ezio4518.questline.feature.today

import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import io.github.ezio4518.questline.core.model.Tier
import io.github.ezio4518.questline.core.rules.Command
import io.github.ezio4518.questline.feature.components.TaskAction
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class TodayScreenTest {
    private val actions = mutableListOf<TaskAction>()
    private var banner by mutableStateOf<String?>(null)

    @Test
    fun onAWonDayATaskGoesToMainOnlyWhenTheFingerLetsGo() = runComposeUiTest {
        val fake = FakeToday(sampleNow())
        for (task in fake.today.tiers.first().tasks) fake.send(Command.Complete(task.id))
        show(fake.today)
        val task = fake.today.tiers.first { it.key == Tier.SIDE }.tasks.first()
        val row = onNode(hasText(task.title))

        row.performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            repeat(STEPS) { moveBy(Offset(0f, -1.2f * height / STEPS)) }
        }
        waitForIdle()
        assertEquals(emptyList<TaskAction>(), actions.toList())

        row.performTouchInput { up() }
        waitForIdle()
        assertEquals(listOf<TaskAction>(TaskAction.Move(task.id, Tier.MAIN)), actions.toList())
    }

    @Test
    fun aBannerThatComesLaterIsInSight() = runComposeUiTest {
        show(sampleToday())
        banner = "Reminders are off"
        waitForIdle()
        val shown = onNode(hasText("Reminders are off")).fetchSemanticsNode()
        assertEquals(shown.size.height.toFloat(), shown.boundsInRoot.height)
    }

    private fun ComposeUiTest.show(today: TodayState) {
        setContent {
            QuestlineTheme(dark = true) {
                TodayScreen(
                    today = today,
                    onAction = { actions += it },
                    onAdd = { _, _ -> },
                    onRitualOpen = {},
                    onEventOpen = {},
                    onCalendarFix = {},
                    banner = banner?.let { text -> { Text(text, Modifier.height(80.dp)) } }
                )
            }
        }
        waitForIdle()
    }

    private companion object {
        const val STEPS = 20
    }
}
