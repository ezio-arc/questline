package io.github.ezio4518.questline.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.github.ezio4518.questline.core.connect.ConnectProblem
import io.github.ezio4518.questline.core.data.ConnectionState
import io.github.ezio4518.questline.core.model.InboxSource
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import io.github.ezio4518.questline.feature.components.theme.Spacing
import org.junit.Rule
import org.junit.Test

class ConnectionsScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_6A)

    private fun shoot(dark: Boolean = true, content: @Composable () -> Unit) = paparazzi.snapshot {
        QuestlineTheme(dark = dark) {
            Surface {
                Column(Modifier.padding(Spacing.xl)) { content() }
            }
        }
    }

    @Test
    fun rows() = shoot {
        ConnectionRows(
            ConnectionsState(
                listOf(
                    ConnectionState(InboxSource.JIRA),
                    ConnectionState(InboxSource.GITHUB, "asha-codes")
                )
            ),
            ConnectionActions()
        )
    }

    @Test
    fun rowsWithProblems() = shoot(dark = false) {
        ConnectionRows(
            ConnectionsState(
                listOf(
                    ConnectionState(InboxSource.JIRA, "Asha Rao", ConnectProblem.WRONG_TOKEN),
                    ConnectionState(InboxSource.GITHUB, "asha-codes", ConnectProblem.SOME_ITEMS)
                )
            ),
            ConnectionActions()
        )
    }

    @Test
    fun jiraForm() = shoot { Form(InboxSource.JIRA, ConnectProblem.WRONG_TOKEN) }

    @Test
    fun jiraFormWithTheLargestFont() {
        val large = DeviceConfig.PIXEL_6A.copy(screenHeight = 4200, fontScale = 2f)
        paparazzi.unsafeUpdateConfig(large)
        shoot { Form(InboxSource.JIRA, ConnectProblem.WRONG_SITE) }
    }

    @Test
    fun githubForm() = shoot(dark = false) {
        Form(InboxSource.GITHUB, ConnectProblem.NOT_ALLOWED)
    }

    @Composable
    private fun Form(source: InboxSource, problem: ConnectProblem) =
        ConnectForm(source, problem, onLinkOpen = {}) {
            LoginFields(
                login = TypedLogin("made-up", "acme.atlassian.net", "asha@example.com"),
                asksForSite = source == InboxSource.JIRA,
                onChange = {},
                onDone = {}
            )
        }
}
