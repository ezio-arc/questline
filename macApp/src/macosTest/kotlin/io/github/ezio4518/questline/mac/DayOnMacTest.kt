package io.github.ezio4518.questline.mac

import io.github.ezio4518.questline.core.data.CommandResult
import io.github.ezio4518.questline.core.data.Quests
import io.github.ezio4518.questline.core.data.Surface
import io.github.ezio4518.questline.core.rules.Command
import io.github.ezio4518.questline.core.rules.ShowCatchUp
import io.github.ezio4518.questline.core.rules.parseQuickAdd
import io.github.ezio4518.questline.core.rules.toNewTask
import io.github.ezio4518.questline.core.sync.SyncOutcome
import io.github.ezio4518.questline.core.sync.SyncProblem
import io.github.ezio4518.questline.core.testing.FakeClock
import io.github.ezio4518.questline.core.testing.InMemoryTaskRepository
import io.github.ezio4518.questline.core.testing.testQuests
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private val DONE = SyncOutcome.Done(received = 0, sent = 0)

@OptIn(ExperimentalCoroutinesApi::class)
class DayOnMacTest {
    private val clock = FakeClock(Instant.parse("2026-12-28T10:00:00Z"))
    private var syncs = 0
    private var onSync: suspend () -> SyncOutcome? = { DONE }
    private val catchUps = mutableListOf<ShowCatchUp>()
    private lateinit var quests: Quests
    private lateinit var day: DayOnMac

    private fun runDays(test: suspend TestScope.() -> Unit) = runTest {
        quests = testQuests(InMemoryTaskRepository(), backgroundScope, clock)
        day = DayOnMac(quests, clock) {
            syncs++
            onSync()
        }
        backgroundScope.launch {
            quests.results.collect { result ->
                catchUps += (result as CommandResult.Saved).decision.effects
                    .filterIsInstance<ShowCatchUp>()
            }
        }
        day.look()
        quests.send(Command.Add(parseQuickAdd("File taxes !", quests.today()).toNewTask()))
        test()
    }

    /** What the alarm of the notices does. */
    private suspend fun clockOpensTheDay() {
        day.prepare()
        quests.send(Command.StartDay, Surface.NOTIFICATION)
    }

    private suspend fun task() = quests.snapshots.first().state.tasks.single()

    @Test
    fun aWeekInWhichOnlyTheMacRunsIsOnePushAndACatchUp() = runDays {
        repeat(7) {
            clock.instant += 1.days
            clockOpensTheDay()
        }
        assertEquals(1, task().pushCount)
        assertEquals(false, task().needsDecision)

        day.look()
        runCurrent()
        assertEquals(1, catchUps.size)
        assertEquals(quests.today(), task().plannedDate)
    }

    @Test
    fun whatAnotherDeviceDidComesBeforeTheDayMovesTasksOn() = runDays {
        clock.instant += 3.days
        onSync = {
            quests.send(Command.FinishedOutside(task().id), Surface.SYNC)
            DONE
        }
        day.look()
        runCurrent()
        assertEquals(0, task().pushCount)
        assertEquals(emptyList(), catchUps)
    }

    @Test
    fun theClockBringsChangesOnlyForANewDay() = runDays {
        clock.instant += 10.minutes
        day.prepare()
        assertEquals(1, syncs)
        clock.instant += 1.days
        clockOpensTheDay()
        clockOpensTheDay()
        assertEquals(2, syncs)
    }

    @Test
    fun aLookRightAfterASyncDoesNotWaitForAnother() = runDays {
        clock.instant += 1.days
        clockOpensTheDay()
        day.look()
        day.look()
        assertEquals(2, syncs)
    }

    @Test
    fun aSyncThatFailedIsTriedAgainAtTheNextLook() = runDays {
        clock.instant += 1.days
        onSync = { SyncOutcome.Failed(SyncProblem.OFFLINE) }
        clockOpensTheDay()
        day.look()
        assertEquals(3, syncs)
    }
}
