package io.github.ezio4518.questline.feature.components

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import org.junit.Rule
import org.junit.Test

/** The largest font of Android, on a page long enough to show all of the rows. */
class LargestFontScreenshotTest {
    // Paparazzi makes a long page so small that nobody could read it.
    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_6A.copy(screenHeight = 3200, fontScale = 2f),
        useDeviceResolution = true
    )

    @Test
    fun rows() = paparazzi.snapshot { QuestlineTheme(dark = true) { Rows() } }
}
