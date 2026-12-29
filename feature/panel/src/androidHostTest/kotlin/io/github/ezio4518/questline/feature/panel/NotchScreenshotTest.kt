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
import io.github.ezio4518.questline.core.data.Decision
import io.github.ezio4518.questline.core.model.Area
import io.github.ezio4518.questline.core.model.CalendarProblem
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.rules.Command
import io.github.ezio4518.questline.core.rules.State
import io.github.ezio4518.questline.core.words.ClassicWords
import io.github.ezio4518.questline.core.words.GenZWords
import io.github.ezio4518.questline.core.words.Words
import io.github.ezio4518.questline.feature.components.QuickAddInput
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import io.github.ezio4518.questline.feature.prompts.Message
import io.github.ezio4518.questline.feature.prompts.MessageBar
import io.github.ezio4518.questline.feature.prompts.Prompt
import io.github.ezio4518.questline.feature.today.TodayState
import io.github.ezio4518.questline.feature.today.sampleToday
import io.github.ezio4518.questline.feature.today.sampleTodayWithAreas
import kotlinx.coroutines.flow.emptyFlow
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
        area: Area? = null,
        prompt: Prompt? = null,
        draft: QuickAddInput? = null,
        words: Words = GenZWords,
        message: Message? = null
    ) = paparazzi.snapshot {
        QuestlineTheme(words = words) {
            NotchTheme {
                Box(Modifier.fillMaxSize().background(Color.LightGray)) {
                    NotchScreen(
                        openness = { openness },
                        place = place,
                        ears = today.ears(),
                        today = today,
                        area = area,
                        prompt = prompt,
                        draft = draft,
                        // An open one asks for the keyboard, which these pictures can't show.
                        isOpen = false,
                        cheers = emptyFlow(),
                        onAreaChoose = {},
                        onAnswer = {},
                        onDraftChange = {},
                        onDraftLeave = {},
                        onAdd = {},
                        onAction = {},
                        onAppOpen = {},
                        onEventOpen = {}
                    ) {
                        MessageBar(message, onUndo = {}, onTimeUp = {}, sideSpace = 0.dp)
                    }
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
    fun oneArea() = shoot(today = sampleTodayWithAreas(), area = Area.WORK)

    @Test
    fun classic() = shoot(words = ClassicWords)

    @Test
    fun emptyDayIsOpen() = shoot(today = emptyDay())

    @Test
    fun brokenCalendar() = shoot(
        today = sampleToday().copy(
            upNext = null,
            calendarProblem = CalendarProblem.NOT_ALLOWED
        )
    )

    @Test
    fun message() = shoot(message = Message(undo = MOVED) { "Moved to tomorrow" })

    /** The open panel fades in above the closed notch. */
    @Test
    fun halfOpenWithReducedMotion() =
        shoot(openness = 0.5f, place = NotchPlace(DpSize(185.dp, 32.dp), reducesMotion = true))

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
        val MOVED = Decision(Command.OpenApp, State(), emptyList(), TODAY)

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
