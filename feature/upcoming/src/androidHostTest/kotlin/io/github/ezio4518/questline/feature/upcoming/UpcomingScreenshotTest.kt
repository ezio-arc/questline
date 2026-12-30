package io.github.ezio4518.questline.feature.upcoming

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.github.ezio4518.questline.core.model.CalendarProblem
import io.github.ezio4518.questline.core.model.EventId
import io.github.ezio4518.questline.core.model.EventLink
import io.github.ezio4518.questline.core.model.EventTime
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.model.Tier
import io.github.ezio4518.questline.core.words.ClassicWords
import io.github.ezio4518.questline.core.words.GenZWords
import io.github.ezio4518.questline.core.words.Words
import io.github.ezio4518.questline.feature.components.EventHours
import io.github.ezio4518.questline.feature.components.MeetingActions
import io.github.ezio4518.questline.feature.components.MeetingState
import io.github.ezio4518.questline.feature.components.Place
import io.github.ezio4518.questline.feature.components.Section
import io.github.ezio4518.questline.feature.components.TaskRowState
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.toInstant
import org.junit.Rule
import org.junit.Test

/** Draws the whole screen on a 6.1 inch phone and compares it with the saved picture. */
private val CHRISTMAS = LocalDate(2026, 12, 25)

class UpcomingScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = PHONE)

    private val upcoming = UpcomingState(
        today = LocalDate(2026, 12, 24),
        days = listOf(
            Section(
                LocalDate(2026, 12, 25),
                listOf(
                    row("a", "Renew bike insurance", Tier.MAIN),
                    row("b", "Gym", Tier.SIDE).copy(pushCount = 1, estimateMin = 60)
                )
            ),
            Section(LocalDate(2026, 12, 26), emptyList()),
            Section(LocalDate(2026, 12, 27), listOf(row("c", "Order protein", Tier.BONUS))),
            Section(LocalDate(2028, 1, 4), listOf(row("d", "Renew the passport", Tier.SIDE)))
        ),
        meetings = mapOf(
            LocalDate(2026, 12, 25) to listOf(
                meeting("Christmas", EventTime.AllDay(CHRISTMAS, LocalDate(2026, 12, 26))),
                meeting("Pay rent", timed("11:00", "11:30")).copy(asksForTask = true),
                meeting("Design review", timed("14:00", "14:45")),
                meeting("All hands", timed("17:00", "18:00")).copy(isOptional = true)
            ),
            LocalDate(2026, 12, 26) to emptyList(),
            LocalDate(2026, 12, 27) to emptyList()
        ),
        lastRead = LocalDate(2026, 12, 31)
    )

    private fun timed(start: String, end: String): EventTime {
        fun at(time: String) = CHRISTMAS.atTime(LocalTime.parse(time)).toInstant(TimeZone.UTC)
        return EventTime.Timed(at(start), at(end))
    }

    private fun meeting(title: String, time: EventTime): MeetingState {
        val start = Instant.parse("2026-12-25T08:30:00Z")
        val link = EventLink(EventId(title), start, start)
        return MeetingState(link, EventHours(time, CHRISTMAS, TimeZone.UTC), title)
    }

    private fun row(id: String, title: String, tier: Tier) =
        TaskRowState(TaskId(id), title, tier, place = Place.UPCOMING)

    private fun shoot(
        words: Words = GenZWords,
        dark: Boolean = true,
        upcoming: UpcomingState = this.upcoming
    ) = paparazzi.snapshot {
        QuestlineTheme(dark = dark, words = words) {
            UpcomingScreen(upcoming, {}, MeetingActions(), {})
        }
    }

    @Test
    fun genZ() = shoot()

    @Test
    fun lightClassic() = shoot(words = ClassicWords, dark = false)

    @Test
    fun brokenCalendar() {
        val problem = CalendarProblem.NOT_ALLOWED
        shoot(
            upcoming = upcoming.copy(
                meetings = emptyMap(),
                calendarProblem = problem,
                lastRead = null
            )
        )
    }

    @Test
    fun largestFont() {
        paparazzi.unsafeUpdateConfig(PHONE.copy(screenHeight = 3400, fontScale = 2f))
        shoot()
    }

    private companion object {
        val PHONE = DeviceConfig.PIXEL_6A
    }
}
