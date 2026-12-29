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
                    ConnectionState(InboxSource.GITHUB, "asha-codes", ConnectProblem.OFFLINE)
                )
            ),
            ConnectionActions()
        )
    }

    @Test
    fun jiraForm() = shoot {
        ConnectForm(InboxSource.JIRA, ConnectProblem.WRONG_TOKEN, onLinkOpen = {}) {}
    }

    @Test
    fun githubForm() = shoot(dark = false) {
        ConnectForm(InboxSource.GITHUB, ConnectProblem.NOT_ALLOWED, onLinkOpen = {}) {}
    }
}
