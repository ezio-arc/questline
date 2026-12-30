package io.github.ezio4518.questline.feature.settings

import androidx.compose.material3.Surface
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.github.ezio4518.questline.core.data.BackupState
import io.github.ezio4518.questline.core.sync.User
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.junit.Rule
import org.junit.Test

class AccountScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_6A.copy(screenHeight = 900))

    private fun shoot(work: AccountWork?) = paparazzi.snapshot {
        val syncedAt = LocalDateTime(
            2026,
            12,
            24,
            17,
            20
        ).toInstant(TimeZone.currentSystemDefault())
        val backup = BackupState(User("me", "me@example.com"), syncedAt = syncedAt)
        QuestlineTheme(dark = true) {
            Surface {
                AccountRows(
                    state = AccountState(backup, work),
                    actions = AccountActions(),
                    today = LocalDate(2026, 12, 24)
                )
            }
        }
    }

    @Test
    fun backedUpToday() = shoot(work = null)

    @Test
    fun signingOut() = shoot(AccountWork.SIGN_OUT)

    @Test
    fun tasksAtRisk() = paparazzi.snapshot {
        QuestlineTheme(dark = true) {
            TasksAtRiskDialog(count = 3, onAnswer = {}, onDismiss = {})
        }
    }
}
