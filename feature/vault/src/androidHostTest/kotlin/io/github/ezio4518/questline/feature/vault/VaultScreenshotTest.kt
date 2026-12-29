package io.github.ezio4518.questline.feature.vault

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.model.Tier
import io.github.ezio4518.questline.core.rules.AppDay
import io.github.ezio4518.questline.core.words.ClassicWords
import io.github.ezio4518.questline.core.words.GenZWords
import io.github.ezio4518.questline.core.words.Words
import io.github.ezio4518.questline.feature.components.Place
import io.github.ezio4518.questline.feature.components.TaskRowState
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import org.junit.Rule
import org.junit.Test

/** Draws the whole screen on a 6.1 inch phone and compares it with the saved picture. */
class VaultScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = PHONE)

    private val tasks = listOf(
        TaskRowState(TaskId("a"), "Learn Kannada basics", Tier.SIDE, place = Place.VAULT),
        TaskRowState(
            TaskId("b"),
            "Backup old laptop photos before the disk gives up",
            Tier.SIDE,
            estimateMin = 90,
            place = Place.VAULT
        ),
        TaskRowState(TaskId("c"), "Read about index funds", Tier.BONUS, place = Place.VAULT),
        TaskRowState(TaskId("d"), "Renew the passport", Tier.MAIN, place = Place.VAULT)
    )

    private val today = AppDay(LocalDate(2026, 12, 24), startsAt = LocalTime(4, 0))

    private fun shoot(
        tasks: List<TaskRowState> = this.tasks,
        words: Words = GenZWords,
        dark: Boolean = true
    ) = paparazzi.snapshot {
        QuestlineTheme(dark = dark, words = words) {
            VaultScreen(VaultState(today, tasks), onAction = {}, onAdd = { _, _ -> })
        }
    }

    @Test
    fun genZ() = shoot()

    @Test
    fun lightClassic() = shoot(words = ClassicWords, dark = false)

    @Test
    fun largestFont() {
        paparazzi.unsafeUpdateConfig(PHONE.copy(screenHeight = 2800, fontScale = 2f))
        shoot()
    }

    @Test
    fun empty() = shoot(tasks = emptyList())

    private companion object {
        val PHONE = DeviceConfig.PIXEL_6A
    }
}
