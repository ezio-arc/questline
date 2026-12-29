package io.github.ezio4518.questline.core.data

import io.github.ezio4518.questline.core.model.AppSettings
import io.github.ezio4518.questline.core.model.Settings
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.rules.Command
import io.github.ezio4518.questline.core.rules.NewTask
import io.github.ezio4518.questline.core.rules.State
import io.github.ezio4518.questline.core.rules.TaskDetails
import io.github.ezio4518.questline.core.testing.FakeClock
import io.github.ezio4518.questline.core.testing.InMemorySettingsRepository
import io.github.ezio4518.questline.core.testing.InMemoryTaskRepository
import io.github.ezio4518.questline.core.testing.RecordingLogger
import io.github.ezio4518.questline.core.testing.testQuests
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

private val TODAY = LocalDate(2026, 12, 25)

@OptIn(ExperimentalCoroutinesApi::class)
class QuestsTest {
    private val clock = FakeClock(Instant.parse("2026-12-25T11:00:20Z"))
    private val repository = InMemoryTaskRepository()
    private val logger = RecordingLogger()

    private fun TestScope.quests() = testQuests(repository, backgroundScope, clock, logger = logger)

    private fun add(title: String) = Command.Add(NewTask(TaskDetails(title), TODAY))

    private fun TestScope.watch(quests: Quests): List<CommandResult> {
        val results = mutableListOf<CommandResult>()
        backgroundScope.launch { quests.results.toList(results) }
        runCurrent()
        return results
    }

    private val titles get() = repository.state.value.tasks.map { it.title }

    @Test
    fun everybodyHearsWhatHappened() = runTest {
        val quests = quests()
        val heard = watch(quests)

        val result = assertIs<CommandResult.Saved>(quests.send(add("Gym"), Surface.SHARE))
        runCurrent()

        assertEquals(listOf<CommandResult>(result), heard)
        assertEquals(Surface.SHARE, result.surface)
        assertEquals(listOf("Gym"), titles)
    }

    // On one test thread, nothing could get out of order.
    @Test
    fun theOrderOfTheTapsCounts() = runTest {
        val scope = CoroutineScope(Dispatchers.Default)
        repeat(50) {
            val repository = InMemoryTaskRepository()
            val quests = testQuests(repository, scope, clock)
            val numbers = List(20) { it.toString() }

            numbers.map { async(start = CoroutineStart.UNDISPATCHED) { quests.send(add(it)) } }
                .awaitAll()

            assertEquals(numbers, repository.state.value.tasks.map { it.title })
        }
        scope.cancel()
    }

    @Test
    fun aChangeIsSavedWhenTheScreenIsGone() = runTest {
        val quests = quests()
        val disk = CompletableDeferred<Unit>()
        repository.beforeSaving = disk::await
        val screen = launch {
            launch { quests.send(add("Gym")) }
            launch { quests.send(add("Bank")) }
        }
        runCurrent()
        screen.cancelAndJoin()
        assertEquals(emptyList(), titles)

        disk.complete(Unit)
        runCurrent()

        assertEquals(listOf("Gym", "Bank"), titles)
    }

    @Test
    fun everybodyHearsOfAChangeWhoseScreenIsGone() = runTest {
        val quests = quests()
        val heard = watch(quests)
        val disk = CompletableDeferred<Unit>()
        repository.beforeSaving = disk::await

        val screen = launch { quests.send(add("Gym")) }
        runCurrent()
        screen.cancelAndJoin()
        disk.complete(Unit)
        runCurrent()

        assertIs<CommandResult.Saved>(heard.single())
    }

    @Test
    fun aFailureIsToldAndTheNextChangeWorks() = runTest {
        val quests = quests()
        val heard = watch(quests)
        repository.beforeSaving = { error("disk full") }

        assertEquals(
            CommandResult.Failed(Surface.PANEL),
            quests.send(add("Gym"), Surface.PANEL)
        )
        repository.beforeSaving = {}
        assertIs<CommandResult.Saved>(quests.send(add("Bank")))
        runCurrent()

        assertEquals(2, heard.size)
        assertEquals(listOf("Bank"), titles)
        val entry = logger.entries.single()
        assertEquals("CHANGE_NOT_SAVED SURFACE=PANEL CHANGE=NEW_TASK", entry.text)
    }

    @Test
    fun undoTakesTheLastChangeBack() = runTest {
        val quests = quests()
        quests.send(add("Gym"))
        val before = repository.state.value
        val id: TaskId = before.tasks.single().id
        val pushed = assertIs<CommandResult.Saved>(quests.send(Command.Push(id)))

        assertTrue(quests.undo(pushed.decision))

        assertEquals(before.tasks, repository.state.value.tasks)
        assertEquals(emptyList(), quests.pushHistory(id).first())
    }

    @Test
    fun theClockTicksAtEachFullMinute() = runTest {
        val seen = mutableListOf<Snapshot>()
        backgroundScope.launch { quests().snapshots.toList(seen) }
        runCurrent()
        assertEquals(1, seen.size)

        clock.instant += 40.seconds
        advanceTimeBy(40.seconds)
        runCurrent()
        assertEquals(2, seen.size)

        clock.instant += 1.minutes
        advanceTimeBy(1.minutes)
        runCurrent()
        assertEquals(clock.instant, seen.last().now.instant)
    }

    @Test
    fun aDayThatStartsWhileTheAppIsOpenIsOpenedToo() = runTest {
        val quests = quests()
        val open = launch { quests.keepDayOpen() }
        runCurrent()
        quests.send(add("Gym"))

        clock.instant += 1.days
        advanceTimeBy(1.minutes)
        runCurrent()
        open.cancel()

        val task = repository.state.value.tasks.single()
        assertEquals(LocalDate(2026, 12, 26), task.plannedDate)
        assertEquals(1, task.pushCount)
    }

    @Test
    fun aNewSettingCountsAtOnce() = runTest {
        val settings = InMemorySettingsRepository()
        val quests = testQuests(repository, backgroundScope, clock, settings = settings)
        quests.send(add("Gym"))
        val id = repository.state.value.tasks.single().id

        settings.update { it.copy(rules = Settings(escalation = false, mainQuestCap = 3)) }
        quests.send(Command.Push(id))

        assertEquals(0, repository.state.value.tasks.single().pushCount)
        assertEquals(3, quests.snapshots.first().state.settings.mainQuestCap)
    }

    @Test
    fun aLaterDayBoundaryKeepsTheOldDay() = runTest {
        val settings = InMemorySettingsRepository()
        val quests = testQuests(repository, backgroundScope, clock, settings = settings)
        assertEquals(TODAY, quests.today())

        settings.update { it.copy(rules = Settings(dayBoundary = LocalTime(12, 0))) }

        assertEquals(LocalDate(2026, 12, 24), quests.today())
    }

    @Test
    fun everybodyHearsOfAnUndoOnlyWhenItFailed() = runTest {
        val quests = quests()
        val first = assertIs<CommandResult.Saved>(quests.send(add("Gym"))).decision
        val second = assertIs<CommandResult.Saved>(quests.send(add("Bank"))).decision
        val heard = watch(quests)

        assertTrue(quests.undo(second, Surface.PANEL))
        repository.beforeSaving = { error("disk full") }
        assertFalse(quests.undo(first, Surface.PANEL))
        runCurrent()

        assertEquals(listOf<CommandResult>(CommandResult.Failed(Surface.PANEL)), heard)
        assertEquals("CHANGE_NOT_SAVED SURFACE=PANEL CHANGE=UNDO", logger.entries.single().text)
    }

    @Test
    fun aCommandForTodayLearnsWhichDayThatIs() = runTest {
        quests().sendForToday { Command.Add(NewTask(TaskDetails("Gym"), it)) }

        assertEquals(TODAY, repository.state.value.tasks.single().plannedDate)
    }

    /** With the defaults instead, a rollover that the user turned off would run. */
    @Test
    fun nothingIsDecidedWithoutTheSettings() = runTest {
        val broken = object : SettingsRepository by InMemorySettingsRepository() {
            override suspend fun read(): AppSettings = error("no")
        }
        val quests = testQuests(repository, backgroundScope, clock, settings = broken)

        assertIs<CommandResult.Failed>(quests.send(add("Gym")))
        assertEquals(emptyList(), titles)
    }

    @Test
    fun tasksThatCanNotBeReadAreTriedAgain() = runTest {
        var tries = 0
        val stored = object : TaskRepository by repository {
            override val state: Flow<State> = flow {
                if (tries++ < 2) error("disk full")
                emitAll(repository.state)
            }
        }
        val quests = testQuests(stored, backgroundScope, clock, logger = logger)

        assertEquals(emptyList(), quests.snapshots.first().state.tasks)
        assertEquals(listOf("TASKS_NOT_READ"), logger.entries.map { it.event })
    }

    @Test
    fun aDayThatCouldNotBeOpenedIsOpenedAMinuteLater() = runTest {
        val quests = quests()
        repository.beforeSaving = { error("disk full") }
        backgroundScope.launch { quests.keepDayOpen() }
        runCurrent()
        assertEquals(null, repository.state.value.day.lastRolloverDate)

        repository.beforeSaving = {}
        clock.instant += 1.minutes
        advanceTimeBy(1.minutes)
        runCurrent()

        assertEquals(TODAY, repository.state.value.day.lastRolloverDate)
    }
}
