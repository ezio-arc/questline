package io.github.ezio4518.questline.feature.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import io.github.ezio4518.questline.core.model.Settings
import io.github.ezio4518.questline.core.words.GenZWords
import io.github.ezio4518.questline.core.words.settings
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant

@OptIn(ExperimentalTestApi::class)
class AnotherDayTest {
    private val texts = GenZWords.settings
    private val late = Settings(dayBoundary = LocalTime(5, 0), wake = LocalTime(3, 0))
    private val early = late.copy(dayBoundary = late.wake)
    private var settings by mutableStateOf(late)

    /** Done keeps the time to wake up, and the day must not start after that. */
    private fun ComposeUiTest.confirmTheWakeUpAt(time: LocalDateTime) {
        val now = time.toInstant(TimeZone.currentSystemDefault())
        val clock = object : Clock {
            override fun now(): Instant = now
        }
        setContent {
            QuestlineTheme { DayRows(settings, { settings = it(settings) }, clock = clock) }
        }
        onNodeWithText(texts.wake).performClick()
        onNodeWithText(GenZWords.done).performClick()
    }

    @Test
    fun aStartOfTheDayThatMakesItAnotherDayWaitsForAYes() = runComposeUiTest {
        confirmTheWakeUpAt(LocalDateTime(2026, 12, 25, 4, 30))

        onNodeWithText(texts.anotherDay).assertExists()
        assertEquals(late, settings)

        onNodeWithText(texts.change).performClick()
        onNodeWithText(texts.anotherDay).assertDoesNotExist()
        assertEquals(early, settings)
    }

    @Test
    fun withoutAYesTheOldStartOfTheDayStays() = runComposeUiTest {
        confirmTheWakeUpAt(LocalDateTime(2026, 12, 25, 4, 30))
        onNodeWithText(GenZWords.cancel).performClick()

        onNodeWithText(texts.anotherDay).assertDoesNotExist()
        assertEquals(late, settings)
    }

    @Test
    fun nobodyIsAskedWhenItStaysTheSameDay() = runComposeUiTest {
        confirmTheWakeUpAt(LocalDateTime(2026, 12, 25, 10, 30))

        onNodeWithText(texts.anotherDay).assertDoesNotExist()
        assertEquals(early, settings)
    }
}
