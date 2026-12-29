package io.github.ezio4518.questline.feature.today

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.github.ezio4518.questline.core.model.Ritual
import io.github.ezio4518.questline.core.words.ClassicWords
import io.github.ezio4518.questline.core.words.GenZWords
import io.github.ezio4518.questline.core.words.Words
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import org.junit.Rule
import org.junit.Test

/** The largest font of Android, on a page long enough to show all of the list. */
class LargestFontScreenshotTest {
    // Paparazzi makes a long page so small that nobody could read it.
    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_6A.copy(screenHeight = 5600, fontScale = 2f),
        useDeviceResolution = true
    )

    private fun shoot(today: TodayState = sampleToday(), words: Words = GenZWords) =
        paparazzi.snapshot {
            QuestlineTheme(dark = true, words = words) {
                TodayScreen(today, {}, { _, _ -> }, {}, {}, {})
            }
        }

    @Test
    fun genZ() = shoot()

    @Test
    fun classic() = shoot(words = ClassicWords)

    @Test
    fun morning() = shoot(sampleToday().copy(ritual = Ritual.LOCK_IN))
}
