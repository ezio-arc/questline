package io.github.ezio4518.questline.feature.panel

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.words.ClassicWords
import io.github.ezio4518.questline.core.words.GenZWords
import io.github.ezio4518.questline.core.words.Words
import io.github.ezio4518.questline.feature.components.QuickAddInput
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import io.github.ezio4518.questline.feature.prompts.Prompt
import io.github.ezio4518.questline.feature.today.TodayState
import io.github.ezio4518.questline.feature.today.sampleToday
import io.github.ezio4518.questline.feature.today.sampleTodayWithAreas
import kotlinx.datetime.LocalDate
import org.junit.Rule
import org.junit.Test

/** The window at the notch of a Mac. The grey area is the screen behind it. */
class NotchScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = WINDOW)

    private fun shoot(
        openness: Float = 1f,
        place: NotchPlace = NotchPlace(DpSize(185.dp, 32.dp)),
        today: TodayState = sampleToday(),
        prompt: Prompt? = null,
        draft: QuickAddInput? = null,
        words: Words = GenZWords
    ) = paparazzi.snapshot {
        QuestlineTheme(words = words) {
            NotchTheme {
                Box(Modifier.fillMaxSize().background(Color.LightGray)) {
                    NotchScreen(
                        openness = { openness },
                        place = place,
                        ears = today.ears(),
                        today = today,
                        prompt = prompt,
                        draft = draft,
                        onAnswer = {},
                        onDraftChange = {},
                        onAdd = {},
                        onAction = {},
                        onAppOpen = {},
                        onEventOpen = {}
                    )
                }
            }
        }
    }

    @Test
    fun closed() = shoot(openness = 0f)

    @Test
    fun closedWithNothingToSay() = shoot(openness = 0f, today = emptyDay())

    @Test
    fun halfOpen() = shoot(openness = 0.5f)

    @Test
    fun open() = shoot()

    @Test
    fun areas() = shoot(today = sampleTodayWithAreas())

    @Test
    fun classic() = shoot(words = ClassicWords)

    @Test
    fun emptyDayIsOpen() = shoot(today = emptyDay())

    @Test
    fun withoutANotch() = shoot(place = NotchPlace(notch = null))

    @Test
    fun quickAdd() = shoot(draft = QuickAddInput("pay rent tmrw 9am !"))

    @Test
    fun quickAddWithNotes() = shoot(
        draft = QuickAddInput(
            "pay rent tmrw 9am !",
            notes = "New account number.\nAsk for a receipt."
        )
    )

    @Test
    fun finalBoss() = shoot(
        prompt = Prompt.FinalBoss(TASK, "Submit visa form", pushCount = 3, since = null, TODAY)
    )

    @Test
    fun pickDate() = shoot(prompt = Prompt.PickDate(TASK, planned = LONG_AGO, today = LONG_AGO))

    private fun emptyDay(): TodayState = sampleToday().run {
        copy(
            upNext = null,
            tiers = tiers.map { it.copy(tasks = emptyList()) },
            done = emptyList(),
            mainDone = 0,
            mainTotal = 0
        )
    }

    private companion object {
        val TASK = TaskId("visa")
        val TODAY = LocalDate(2026, 12, 24)

        /** The calendar of Material circles the real day, so its month must not be on a picture. */
        val LONG_AGO = LocalDate(2025, 5, 15)

        /** The size of [NOTCH_PANEL], at two pixels for each dp. */
        val WINDOW = DeviceConfig(
            screenWidth = 1440,
            screenHeight = 744,
            xdpi = 320,
            ydpi = 320,
            density = Density.XHIGH,
            orientation = ScreenOrientation.LANDSCAPE,
            softButtons = false
        )
    }
}
