package io.github.ezio4518.questline.feature.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import io.github.ezio4518.questline.core.model.EventId
import io.github.ezio4518.questline.core.model.EventLink
import io.github.ezio4518.questline.core.model.EventTime
import io.github.ezio4518.questline.core.words.ClockStyle
import io.github.ezio4518.questline.core.words.GenZWords
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone

@OptIn(ExperimentalTestApi::class)
class ClockStyleTest {
    private var clock by mutableStateOf(ClockStyle.HOURS_12)
    private val picked = mutableListOf<LocalTime>()

    @Test
    fun anEventFollowsAChangeOfTheSetting() = runComposeUiTest {
        val start = Instant.parse("2026-12-24T14:00:00Z")
        val end = start + 45.minutes
        val hours = EventHours(EventTime.Timed(start, end), LocalDate(2026, 12, 24), TimeZone.UTC)
        val link = EventLink(EventId("1"), start, end)
        val meeting = MeetingState(link, hours, "Design review", isOptional = true)
        setContent { QuestlineTheme(clock = clock) { MeetingRow(meeting, MeetingActions()) } }
        onNodeWithText("2:00 – 2:45 pm · Optional").assertExists()

        clock = ClockStyle.HOURS_24
        onNodeWithText("14:00 – 14:45 · Optional").assertExists()
    }

    @Test
    fun theDialogShowsTheHourInTheStyleOfTheDevice() = runComposeUiTest {
        showDialog()
        onAllNodesWithText("19").assertCountEquals(0)

        clock = ClockStyle.HOURS_24
        onAllNodesWithText("19").onFirst().assertExists()
        onNodeWithText(GenZWords.done).performClick()
        assertEquals(listOf(LocalTime(19, 30)), picked)
    }

    private fun ComposeUiTest.showDialog() = setContent {
        QuestlineTheme(clock = clock) {
            TimeDialog("Reminder", LocalTime(19, 30), onPick = picked::add, onDismiss = {})
        }
    }
}
