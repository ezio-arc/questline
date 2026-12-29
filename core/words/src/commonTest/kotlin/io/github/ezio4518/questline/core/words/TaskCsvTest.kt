package io.github.ezio4518.questline.core.words

import io.github.ezio4518.questline.core.model.Area
import io.github.ezio4518.questline.core.model.Outcome
import io.github.ezio4518.questline.core.model.Rank
import io.github.ezio4518.questline.core.model.RepeatRule
import io.github.ezio4518.questline.core.model.Task
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.model.TaskStatus
import io.github.ezio4518.questline.core.model.Tier
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone

class TaskCsvTest {
    private val created = Instant.parse("2026-12-24T03:35:00Z")
    private val gym = Task(TaskId("a"), "Gym", Tier.SIDE, Rank("a"), created)

    private fun linesOf(vararg tasks: Task) =
        tasksAsCsv(tasks.toList(), GenZWords, TimeZone.of("Asia/Kolkata")).lines()

    @Test
    fun aTaskIsOneLineBelowTheNames() {
        val task = gym.copy(
            tier = Tier.MAIN,
            plannedDate = LocalDate(2026, 12, 26),
            dueDate = LocalDate(2026, 12, 31),
            reminderTime = LocalTime(9, 0),
            repeatRule = RepeatRule(setOf(DayOfWeek.MONDAY)),
            estimateMin = 45,
            area = Area.WORK,
            pushCount = 2,
            status = TaskStatus.Done(created, Outcome.EARLY),
            notes = "Shoes"
        )
        assertEquals(
            listOf(
                "\uFEFFTitle,List,Area,Status,Planned,Due,Reminder,Repeat,Minutes,Pushes," +
                    "Closed,Created,Notes",
                "Gym,Main Quest,Work,Done early,2026-12-26,2026-12-31,09:00,Every Monday,45,2," +
                    "2026-12-24 09:05,2026-12-24 09:05,Shoes",
                ""
            ),
            linesOf(task)
        )
    }

    @Test
    fun aTaskWithoutADayIsInTheVault() {
        assertEquals("Gym,The Vault,,Open,,,,,,0,,2026-12-24 09:05,", linesOf(gym)[1])
    }

    @Test
    fun commasQuotesAndLineBreaksStayInTheirCell() {
        val lines = linesOf(gym.copy(title = """Buy "fresh" milk, now""", notes = "one\ntwo"))
        assertEquals(
            listOf(
                """"Buy ""fresh"" milk, now",The Vault,,Open,,,,,,0,,2026-12-24 09:05,"one""",
                """two""""
            ),
            lines.slice(1..2)
        )
    }

    @Test
    fun aTitleIsNeverAFormula() {
        for (start in listOf("=", "+", "-", "@", "＝", "＋", "－", "＠", "\t")) {
            val title = "${start}HYPERLINK(1)"
            assertEquals("'$title", linesOf(gym.copy(title = title))[1].substringBefore(","))
        }
    }

    @Test
    fun hindiAndEmojisStayAsTheyAre() {
        val title = "माँ को फ़ोन करना 📞"
        assertEquals(title, linesOf(gym.copy(title = title))[1].substringBefore(","))
    }
}
