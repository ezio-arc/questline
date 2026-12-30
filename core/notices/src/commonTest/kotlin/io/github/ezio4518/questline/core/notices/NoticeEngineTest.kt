package io.github.ezio4518.questline.core.notices

import io.github.ezio4518.questline.core.data.Quests
import io.github.ezio4518.questline.core.model.NoticeKind
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.rules.Command
import io.github.ezio4518.questline.core.rules.parseQuickAdd
import io.github.ezio4518.questline.core.rules.toNewTask
import io.github.ezio4518.questline.core.testing.FakeClock
import io.github.ezio4518.questline.core.testing.InMemoryTaskRepository
import io.github.ezio4518.questline.core.testing.testQuests
import io.github.ezio4518.questline.core.words.ClockStyle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

@OptIn(ExperimentalCoroutinesApi::class)
class NoticeEngineTest {
    private val clock = FakeClock(at("10:00"))
    private val settings = onlyReminders()
    private val phone = FakePhone()
    private lateinit var quests: Quests
    private lateinit var engine: NoticeEngine

    private fun at(time: String) = Instant.parse("2026-12-24T$time:00Z")

    private fun runEngine(test: suspend TestScope.() -> Unit) = runTest {
        quests = testQuests(InMemoryTaskRepository(), backgroundScope, clock, settings = settings)
        engine = testEngine(quests, settings, phone).also {
            it.startIn(backgroundScope)
        }
        quests.send(Command.OpenApp)
        test()
    }

    private suspend fun TestScope.send(command: Command) {
        quests.send(command)
        runCurrent()
    }

    private suspend fun TestScope.add(typed: String): TaskId {
        val today = quests.snapshots.first().now.today
        send(Command.Add(parseQuickAdd(typed, today).toNewTask()))
        return quests.snapshots.first().state.tasks.last().id
    }

    private suspend fun ringAt(time: String) {
        clock.instant = at(time)
        engine.tick()
    }

    @Test
    fun theAlarmIsSetForTheNextReminder() = runEngine {
        add("Dinner 8pm")
        assertEquals(at("20:00"), phone.alarm)
        val gym = add("Gym 7pm")
        assertEquals(at("19:00"), phone.alarm)
        send(Command.Complete(gym))
        assertEquals(at("20:00"), phone.alarm)
    }

    @Test
    fun aReminderIsSaidOnce() = runEngine {
        add("Gym 7pm")
        ringAt("19:00")
        engine.tick()
        assertEquals(listOf("Gym, now. | Side Quest · 7:00 pm"), phone.said)
        assertEquals(at("04:00") + 1.days, phone.alarm)
    }

    @Test
    fun aTimeThatIsAlreadyOverDoesNotRing() = runEngine {
        add("Gym 7am")
        engine.tick()
        assertEquals(emptyList(), phone.said)
    }

    /** The phone was off, or Android took its time, and then the user changes something. */
    @Test
    fun aLateAlarmIsNotLostWhenSomethingElseChanges() = runEngine {
        add("Gym 7pm")
        clock.instant = at("19:20")
        add("Call mum")
        assertEquals(listOf("Gym | Side Quest · 7:00 pm"), phone.said)
    }

    @Test
    fun remindersCloseTogetherMakeOneSound() = runEngine {
        add("Gym 7pm")
        add("Water plants 7pm")
        add("Dinner 19:04")
        add("Read 19:30")
        ringAt("19:00")
        ringAt("19:04")
        ringAt("19:30")
        assertEquals(listOf(false, true, true, false), phone.silent)
    }

    @Test
    fun snoozeRingsAgainInAnHour() = runEngine {
        val gym = add("Gym 7pm")
        ringAt("19:00")
        engine.snooze(gym)
        assertEquals(at("20:00"), phone.alarm)
        assertEquals(emptySet<String>(), phone.shown.keys)
        ringAt("20:00")
        assertEquals(2, phone.said.size)
        assertEquals(emptyMap(), phone.log.snoozed)
    }

    @Test
    fun aSnoozedReminderFollowsItsTaskToAnotherDay() = runEngine {
        val gym = add("Gym 7pm")
        ringAt("19:00")
        engine.snooze(gym)
        send(Command.PickDate(gym, LocalDate(2026, 12, 25)))
        ringAt("20:00")
        assertEquals(1, phone.said.size)

        clock.instant = at("19:00") + 1.days
        send(Command.OpenApp)
        assertEquals(2, phone.said.size)
    }

    @Test
    fun anotherTimeEndsTheSnooze() = runEngine {
        val gym = add("Gym 7pm")
        ringAt("19:00")
        engine.snooze(gym)
        send(Command.Edit(gym) { it.copy(reminderTime = LocalTime(21, 0)) })
        assertEquals(at("21:00"), phone.alarm)
        ringAt("20:00")
        assertEquals(1, phone.said.size)
        ringAt("21:00")
        assertEquals(2, phone.said.size)
    }

    @Test
    fun turningRemindersOffForAMomentKeepsASnooze() = runEngine {
        val gym = add("Gym 7pm")
        ringAt("19:00")
        engine.snooze(gym)
        val before = settings.settings.first()
        settings.update { it.copy(mutedNotices = NoticeKind.entries.toSet()) }
        runCurrent()
        settings.update { before }
        runCurrent()
        assertEquals(at("20:00"), phone.alarm)
    }

    @Test
    fun aReminderHasItsSoundAgainOnceTheOneBeforeIsHandled() = runEngine {
        val gym = add("Gym 7pm")
        add("Call bank 19:04")
        ringAt("19:00")
        send(Command.Complete(gym))
        ringAt("19:04")
        assertEquals(listOf(false, false), phone.silent)
    }

    @Test
    fun aClockThatWasSetBackTakesNoSoundAway() = runEngine {
        add("Dinner 6:30pm")
        ringAt("19:00")
        clock.instant = at("18:40")
        add("Read 6:45pm")
        ringAt("18:45")
        assertEquals(listOf(false, false), phone.silent)
    }

    @Test
    fun aReminderSaysNowOnlyWhileThatIsTrue() = runEngine {
        val gym = add("Gym 7pm")
        ringAt("19:04")
        engine.snooze(gym)
        ringAt("20:04")
        assertEquals(
            listOf("Gym, now. | Side Quest · 7:00 pm", "Gym | Side Quest · 7:00 pm"),
            phone.said
        )
    }

    @Test
    fun aReminderOnTheScreenFollowsItsTask() = runEngine {
        val gym = add("Gym 7pm")
        ringAt("19:00")
        send(Command.Edit(gym) { it.copy(title = "Swim") })
        assertEquals("Swim, now. | Side Quest · 7:00 pm", phone.shown.values.single().line)
        assertEquals(1, phone.said.size)
    }

    @Test
    fun aReminderOnTheScreenFollowsTheClockOfThePhone() = runEngine {
        add("Gym 7pm")
        ringAt("19:00")
        phone.style.value = ClockStyle.HOURS_24
        runCurrent()
        assertEquals("Gym, now. | Side Quest · 19:00", phone.shown.values.single().line)
        assertEquals(1, phone.said.size)
    }

    @Test
    fun aDailyTaskRemindsAlsoWhileTheUserIsAway() = runEngine {
        add("Vitamins 9am every day")
        for (days in 1..3) {
            clock.instant = at("04:00") + days.days
            engine.tick()
            clock.instant = at("09:00") + days.days
            engine.tick()
        }
        assertEquals(3, phone.said.size)
    }

    @Test
    fun everyLookSetsTheAlarmAgain() = runEngine {
        add("Gym 7pm")
        phone.alarm = null
        engine.tick()
        assertEquals(at("19:00"), phone.alarm)
    }

    @Test
    fun theDayTurnsWithTheAppClosed() = runEngine {
        add("Gym 7pm")
        ringAt("19:00")
        assertEquals(at("04:00") + 1.days, phone.alarm)

        clock.instant = at("04:00") + 1.days
        engine.tick()
        val gym = quests.snapshots.first().state.tasks.single()
        assertEquals("2026-12-25", gym.plannedDate.toString())
        assertEquals(1, gym.pushCount)
        assertEquals(at("19:00") + 1.days, phone.alarm)
        assertEquals(emptySet<String>(), phone.shown.keys)
    }

    /** One push for a week away, and not seven. */
    @Test
    fun afterADayAwayTheTasksWaitForTheUser() = runEngine {
        add("Gym 7pm")
        for (days in 1..7) {
            clock.instant = at("04:00") + days.days
            engine.tick()
        }
        assertEquals(1, quests.snapshots.first().state.tasks.single().pushCount)
        assertEquals(at("04:00") + 8.days, phone.alarm)

        quests.send(Command.OpenApp)
        val gym = quests.snapshots.first()
        assertEquals(1, gym.state.tasks.single().pushCount)
        assertEquals(gym.now.today, gym.state.tasks.single().plannedDate)
    }

    @Test
    fun aTaskThatIsDoneTakesItsReminderAway() = runEngine {
        val gym = add("Gym 7pm")
        ringAt("19:00")
        assertEquals(setOf(gym.value), phone.shown.keys)
        send(Command.Complete(gym))
        assertEquals(emptySet<String>(), phone.shown.keys)
    }
}
