package io.github.ezio4518.questline

import io.github.ezio4518.questline.core.data.CommandResult
import io.github.ezio4518.questline.core.data.Surface
import io.github.ezio4518.questline.core.model.Tier
import io.github.ezio4518.questline.core.rules.Command
import io.github.ezio4518.questline.core.rules.NewTask
import io.github.ezio4518.questline.core.rules.Refusal
import io.github.ezio4518.questline.core.rules.TaskDetails
import io.github.ezio4518.questline.core.testing.FakeClock
import io.github.ezio4518.questline.core.testing.InMemoryTaskRepository
import io.github.ezio4518.questline.core.testing.testQuests
import io.github.ezio4518.questline.core.words.GenZWords
import io.github.ezio4518.questline.core.words.refusal
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShareProblemTest {
    @Test
    fun aTaskForADayThatEndedMeanwhileIsNotCalledAdded() = runTest {
        val clock = FakeClock(Instant.parse("2026-12-24T10:00:00Z"))
        val quests = testQuests(InMemoryTaskRepository(), backgroundScope, clock)
        val add = Command.Add(NewTask(TaskDetails("Pasta"), quests.today(), Tier.SIDE))

        assertNull(quests.send(add, Surface.SHARE).problem(GenZWords))
        clock.instant += 1.days
        assertEquals(
            GenZWords.refusal(Refusal.DATE_IN_PAST),
            quests.send(add, Surface.SHARE).problem(GenZWords)
        )
    }

    @Test
    fun aTaskThatCouldNotBeSavedIsNotCalledAdded() {
        assertEquals(GenZWords.notSaved, CommandResult.Failed(Surface.SHARE).problem(GenZWords))
    }
}
