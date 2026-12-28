package io.github.ezio4518.questline.core.data

import io.github.ezio4518.questline.core.model.AppSettings
import io.github.ezio4518.questline.core.model.CalendarSettings
import io.github.ezio4518.questline.core.model.NoticeHealth
import io.github.ezio4518.questline.core.model.NoticeKind
import io.github.ezio4518.questline.core.model.NoticeProblem
import io.github.ezio4518.questline.core.model.Tier
import io.github.ezio4518.questline.core.rules.Command
import io.github.ezio4518.questline.core.rules.NewTask
import io.github.ezio4518.questline.core.rules.TaskDetails
import io.github.ezio4518.questline.core.testing.FakeClock
import io.github.ezio4518.questline.core.testing.FakeNoticeCare
import io.github.ezio4518.questline.core.testing.InMemorySettingsRepository
import io.github.ezio4518.questline.core.testing.InMemoryTaskRepository
import io.github.ezio4518.questline.core.testing.testQuests
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalTime

class NoticeProblemsTest {
    private val settings = InMemorySettingsRepository()
    private val care = FakeNoticeCare(NoticeHealth(isAllowed = false))

    private fun TestScope.quests() = testQuests(
        InMemoryTaskRepository(),
        backgroundScope,
        FakeClock(Instant.parse("2026-12-28T10:00:00Z")),
        settings = settings
    )

    private suspend fun problem(quests: Quests) = care.problems(quests, settings).first()

    @Test
    fun onlyAReminderMakesItAProblem() = runTest {
        val quests = quests()
        assertNull(problem(quests))

        val details = TaskDetails("Call", reminderTime = LocalTime(18, 0))
        quests.send(Command.Add(NewTask(details, quests.today(), Tier.SIDE)))
        assertEquals(NoticeProblem.BLOCKED, problem(quests))

        settings.update { it.copy(mutedNotices = it.mutedNotices + NoticeKind.REMINDER) }
        assertNull(problem(quests))
    }

    @Test
    fun soDoesANoticeBeforeMeetings() = runTest {
        settings.settings.value =
            AppSettings(calendar = CalendarSettings(isOn = true), mutedNotices = emptySet())

        assertEquals(NoticeProblem.BLOCKED, problem(quests()))
    }
}
