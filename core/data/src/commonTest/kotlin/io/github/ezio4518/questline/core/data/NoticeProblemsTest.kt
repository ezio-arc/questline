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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalTime

@OptIn(ExperimentalCoroutinesApi::class)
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
        settings.settings.value = SAYS_EVENTS

        assertEquals(NoticeProblem.BLOCKED, problem(quests()))
    }

    @Test
    fun aClosedOneStaysAwayUntilItWasOver() = runTest {
        settings.settings.value = SAYS_EVENTS
        val seen = mutableListOf<NoticeProblem?>()
        backgroundScope.launch { care.problems(quests(), settings).toList(seen) }
        runCurrent()

        settings.closeBanner(NoticeProblem.BLOCKED)
        runCurrent()
        assertEquals(listOf(NoticeProblem.BLOCKED, null), seen)

        care.health.value = NoticeHealth()
        runCurrent()
        care.health.value = NoticeHealth(isAllowed = false)
        runCurrent()
        assertEquals(listOf(NoticeProblem.BLOCKED, null, NoticeProblem.BLOCKED), seen)
    }

    @Test
    fun aClosedOneIsStillClosedAfterARestart() = runTest {
        settings.settings.value = SAYS_EVENTS
        settings.closeBanner(NoticeProblem.BLOCKED)
        care.health.value = NoticeHealth(isKnown = false)
        val seen = mutableListOf<NoticeProblem?>()
        backgroundScope.launch { care.problems(quests(), settings).toList(seen) }
        runCurrent()

        care.health.value = NoticeHealth(isAllowed = false)
        runCurrent()

        assertEquals(listOf<NoticeProblem?>(null), seen)
    }

    @Test
    fun anotherProblemIsNews() = runTest {
        settings.settings.value = SAYS_EVENTS
        settings.closeBanner(NoticeProblem.BLOCKED)
        care.health.value = NoticeHealth(isExact = false)

        assertEquals(NoticeProblem.LATE, problem(quests()))
    }

    private companion object {
        val SAYS_EVENTS =
            AppSettings(calendar = CalendarSettings(isOn = true), mutedNotices = emptySet())
    }
}
