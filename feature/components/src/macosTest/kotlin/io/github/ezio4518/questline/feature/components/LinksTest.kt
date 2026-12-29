package io.github.ezio4518.questline.feature.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.model.Tier
import io.github.ezio4518.questline.core.words.GenZWords
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class LinksTest {
    private val opened = mutableListOf<String>()
    private val actions = mutableListOf<TaskAction>()

    private fun task(title: String) = TaskRowState(TaskId("a"), title, Tier.SIDE)

    @Test
    fun aTapOnALinkGoesToThePageAndOneBesideItToTheTask() = runComposeUiTest {
        val task = task("https://a.example/x of the bank")
        show { TaskRow(task, onAction = { actions += it }) }
        val title = onNode(hasText(task.title), useUnmergedTree = true)

        title.performTouchInput { click(centerLeft.copy(x = 20f)) }
        waitForIdle()
        assertEquals(listOf("https://a.example/x"), opened)
        assertEquals(emptyList(), actions)

        title.performTouchInput { click(centerRight.copy(x = width - 5f)) }
        waitForIdle()
        assertEquals(1, opened.size)
        assertEquals(listOf<TaskAction>(TaskAction.Open(task.id)), actions)
    }

    @Test
    fun aRowOfARitualThatIsAllLinkStillLeadsToTheTask() = runComposeUiTest {
        var hasOpened = false
        show {
            TriageRow(task("https://a.example/" + "x".repeat(200)), emptyList(), {
                hasOpened = true
            })
        }
        onNode(hasText(GenZWords.openDetails)).performClick()
        waitForIdle()
        assertEquals(true, hasOpened)
        assertEquals(emptyList(), opened)
    }

    private fun ComposeUiTest.show(content: @Composable () -> Unit) = setContent {
        QuestlineTheme(dark = true, words = GenZWords) { LinkOpener({ opened += it }, content) }
    }
}
