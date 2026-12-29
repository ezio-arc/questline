package io.github.ezio4518.questline.feature.rituals

import androidx.compose.runtime.Composable
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.github.ezio4518.questline.core.data.Snapshot
import io.github.ezio4518.questline.core.model.CalendarId
import io.github.ezio4518.questline.core.model.CalendarProblem
import io.github.ezio4518.questline.core.model.CalendarSnapshot
import io.github.ezio4518.questline.core.model.EventId
import io.github.ezio4518.questline.core.model.EventItem
import io.github.ezio4518.questline.core.model.EventResponse
import io.github.ezio4518.questline.core.model.EventTime
import io.github.ezio4518.questline.core.model.EventType
import io.github.ezio4518.questline.core.model.TaskStatus
import io.github.ezio4518.questline.core.words.ClassicWords
import io.github.ezio4518.questline.core.words.GenZWords
import io.github.ezio4518.questline.core.words.Words
import io.github.ezio4518.questline.feature.components.MeetingActions
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import org.junit.Rule
import org.junit.Test

class RitualScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = PHONE)

    private val day = sampleDay()

    private fun shoot(
        words: Words = GenZWords,
        dark: Boolean = true,
        screen: @Composable () -> Unit
    ) = paparazzi.snapshot { QuestlineTheme(dark = dark, words = words, content = screen) }

    @Composable
    private fun LockIn(
        calendar: CalendarSnapshot = CalendarSnapshot.Off,
        day: Snapshot = this.day
    ) = LockInScreen(
        state = lockInState(day, kept = emptySet(), calendar),
        onAction = {},
        onAdd = { _, _ -> },
        onKeep = {},
        onFinish = {},
        onClose = {},
        meetingActions = MeetingActions(),
        onCalendarFix = {}
    )

    private fun event(title: String, startsIn: Duration, optional: Boolean = false) = EventItem(
        id = EventId(title),
        calendarId = CalendarId("me"),
        title = title,
        time = EventTime.Timed(MORNING + startsIn, MORNING + startsIn + 1.hours),
        type = EventType.DEFAULT,
        response = EventResponse.ACCEPTED,
        optional = optional
    )

    @Test
    fun lockInWithMeetings() = shoot {
        val events = listOf(event("Standup", 1.hours), event("All hands", 3.hours, optional = true))
        LockIn(CalendarSnapshot.Connected(events), day.copy(now = day.now.copy(instant = MORNING)))
    }

    @Test
    fun lockInWithoutMeetings() = shoot { LockIn(CalendarSnapshot.Connected(emptyList())) }

    @Test
    fun lockInWithABrokenCalendar() = shoot {
        LockIn(CalendarSnapshot.Broken(CalendarProblem.NOT_ALLOWED))
    }

    @Composable
    private fun WrapUp(state: WrapUpState = wrapUpState(day)) =
        WrapUpScreen(state, onAction = {}, onFinish = {}, onClose = {})

    @Test
    fun lockIn() = shoot { LockIn() }

    @Test
    fun lockInLightClassic() = shoot(ClassicWords, dark = false) { LockIn() }

    @Test
    fun lockInWithTooManyMainQuests() = shoot { LockIn(day = stackedDay()) }

    @Test
    fun lockInLargestFont() {
        paparazzi.unsafeUpdateConfig(LARGEST_FONT)
        shoot { LockIn() }
    }

    @Test
    fun wrapUp() = shoot { WrapUp() }

    @Test
    fun wrapUpLightClassic() = shoot(ClassicWords, dark = false) { WrapUp() }

    @Test
    fun wrapUpWithNothingLeft() = shoot {
        WrapUp(wrapUpState(day).copy(open = emptyList(), tomorrow = emptyList()))
    }

    @Composable
    private fun CatchUp() {
        val ids = day.state.tasks.map { it.id }
        val today = day.now.today
        val before = today.minus(3, DateTimeUnit.DAY)
        val later = before.plus(1, DateTimeUnit.DAY)
        val tasksByDay = mapOf(before to ids.take(2), later to ids.subList(2, 5))
        CatchUpScreen(
            state = catchUpState(day.state, today, tasksByDay),
            onAction = {},
            onMoveAll = {},
            onVaultAll = {},
            onClose = {}
        )
    }

    @Test
    fun catchUp() = shoot { CatchUp() }

    @Test
    fun catchUpLightClassic() = shoot(ClassicWords, dark = false) { CatchUp() }

    @Test
    fun catchUpLargestFont() {
        paparazzi.unsafeUpdateConfig(LARGEST_FONT)
        shoot { CatchUp() }
    }

    @Test
    fun catchUpWithNothingLeftToDecide() = shoot {
        val today = day.now.today
        val done = day.state.tasks.filter { it.status is TaskStatus.Done }.map { it.id }
        CatchUpScreen(
            state = catchUpState(day.state, today, mapOf(today.minus(3, DateTimeUnit.DAY) to done)),
            onAction = {},
            onMoveAll = {},
            onVaultAll = {},
            onClose = {}
        )
    }

    private companion object {
        val MORNING = Instant.parse("2026-12-24T08:00:00Z")
        val PHONE = DeviceConfig.PIXEL_6A
        val LARGEST_FONT = PHONE.copy(screenHeight = 4600, fontScale = 2f)
    }
}
