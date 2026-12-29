package io.github.ezio4518.questline.core.notices

import io.github.ezio4518.questline.core.data.Quests
import io.github.ezio4518.questline.core.model.Task
import io.github.ezio4518.questline.core.model.TaskStatus
import io.github.ezio4518.questline.core.rules.Command
import io.github.ezio4518.questline.core.rules.parseQuickAdd
import io.github.ezio4518.questline.core.rules.toNewTask
import io.github.ezio4518.questline.core.testing.FakeClock
import io.github.ezio4518.questline.core.testing.InMemoryTaskRepository
import io.github.ezio4518.questline.core.testing.testQuests
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

/** The buttons of a reminder, which is about a Main Quest by now. */
class NoticeAnswerTest {
    private val start = Instant.parse("2026-12-24T10:00:00Z")
    private val phone = FakePhone()
    private lateinit var quests: Quests
    private lateinit var engine: NoticeEngine

    private fun runEngine(test: suspend TestScope.(Task) -> Unit) = runTest {
        quests = testQuests(InMemoryTaskRepository(), backgroundScope, FakeClock(start))
        engine = testEngine(quests, onlyReminders(), phone)
        quests.send(Command.OpenApp)
        quests.send(Command.Add(parseQuickAdd("Gym 7pm !", quests.today()).toNewTask()))
        engine.tick()
        test(task())
    }

    private suspend fun task() = quests.snapshots.first().state.tasks.single()

    @Test
    fun pushNeedsNoSecondAnswer() = runEngine { gym ->
        engine.answer(NoticeAction.PUSH, gym.id)
        assertEquals(1, task().pushCount)
    }

    @Test
    fun doneMovesTheAlarmOn() = runEngine { gym ->
        val before = phone.alarm
        engine.answer(NoticeAction.DONE, gym.id)
        assertIs<TaskStatus.Done>(task().status)
        assertEquals(true, phone.alarm!! > before!!)
    }

    @Test
    fun snoozeSetsTheAlarm() = runEngine { gym ->
        engine.answer(NoticeAction.SNOOZE, gym.id)
        assertEquals(start + 1.hours, phone.alarm)
    }

    @Test
    fun whatOpensTheAppChangesNothing() = runEngine { gym ->
        NoticeAction.entries.filter { it.opensApp }.forEach { engine.answer(it, gym.id) }
        assertEquals(gym, task())
    }
}
