package io.github.ezio4518.questline.feature.rituals

import io.github.ezio4518.questline.core.data.CommandResult
import io.github.ezio4518.questline.core.data.Quests
import io.github.ezio4518.questline.core.data.Snapshot
import io.github.ezio4518.questline.core.model.CalendarId
import io.github.ezio4518.questline.core.model.CalendarSnapshot
import io.github.ezio4518.questline.core.model.EventId
import io.github.ezio4518.questline.core.model.EventItem
import io.github.ezio4518.questline.core.model.EventResponse
import io.github.ezio4518.questline.core.model.EventTime
import io.github.ezio4518.questline.core.model.EventType
import io.github.ezio4518.questline.core.model.Ritual
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.model.Tier
import io.github.ezio4518.questline.core.rules.Command
import io.github.ezio4518.questline.core.rules.Now
import io.github.ezio4518.questline.core.rules.parseQuickAdd
import io.github.ezio4518.questline.core.testing.FakeClock
import io.github.ezio4518.questline.core.testing.InMemoryTaskRepository
import io.github.ezio4518.questline.core.testing.testQuests
import io.github.ezio4518.questline.feature.components.TaskRowState
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlin.time.TestTimeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus

@OptIn(ExperimentalCoroutinesApi::class)
class RitualViewModelsTest {
    private val main = StandardTestDispatcher()
    private val day = sampleDay()
    private val time = TestTimeSource()
    private lateinit var quests: Quests

    @BeforeTest
    fun setMain() = Dispatchers.setMain(main)

    @AfterTest
    fun resetMain() = Dispatchers.resetMain()

    private fun runDay(test: suspend TestScope.() -> Unit) = runTest(main) {
        val repository = InMemoryTaskRepository(day.state)
        quests = testQuests(repository, backgroundScope, FakeClock(day.now.instant))
        test()
    }

    private fun TestScope.openLockIn(): LockInViewModel {
        val viewModel = LockInViewModel(quests, flowOf(CalendarSnapshot.Off), time, main)
        backgroundScope.launch { viewModel.state.collect() }
        runCurrent()
        return viewModel
    }

    private val LockInViewModel.shown: LockInState get() = assertNotNull(state.value)

    private fun List<TaskRowState>.titles() = map { it.title }

    @Test
    fun aKeptTaskJoinsItsTier() = runDay {
        val lockIn = openLockIn()
        assertEquals(
            listOf("Submit visa form", "Reply to CA about taxes"),
            lockIn.shown.carried.titles()
        )
        assertEquals(
            listOf("Finish Q4 planning doc"),
            lockIn.shown.tiers.first().tasks.titles()
        )
        assertEquals(105, lockIn.shown.plannedMin)

        lockIn.keep(TaskId("Submit visa form"))
        runCurrent()

        assertEquals(listOf("Reply to CA about taxes"), lockIn.shown.carried.titles())
        assertEquals(
            listOf("Submit visa form", "Finish Q4 planning doc"),
            lockIn.shown.tiers.first().tasks.titles()
        )
    }

    @Test
    fun theQuestionComesBackWhenTheOtherTierIsUndone() = runDay {
        val lockIn = openLockIn()
        val visa = TaskId("Submit visa form")
        val moved = quests.send(Command.Move(visa, Tier.SIDE, below = null))
        runCurrent()
        assertEquals(listOf("Reply to CA about taxes"), lockIn.shown.carried.titles())

        quests.undo(assertIs<CommandResult.Saved>(moved).decision)
        runCurrent()
        assertEquals(visa, lockIn.shown.carried.first().id)
    }

    @Test
    fun aMissingMainQuestCanBeAddedInTheMorning() = runDay {
        val lockIn = openLockIn()
        lockIn.add(parseQuickAdd("Call the bank !", day.now.today))
        runCurrent()
        assertEquals("Call the bank", lockIn.shown.tiers.first().tasks.last().title)
    }

    @Test
    fun tooManyMainQuestsAreSaidInTheMorningToo() = runDay {
        assertNull(openLockIn().shown.stackedCap)
        assertEquals(3, lockInState(stackedDay(), emptySet(), CalendarSnapshot.Off).stackedCap)
    }

    @Test
    fun anAllDayEventStaysForItsWholeDay() {
        val zone = TimeZone.of("America/Los_Angeles")
        val evening = Snapshot(day.state, Now(LATE_IN_LA, zone, LocalTime(4, 0)))
        val today = evening.now.today
        val events = listOf(
            event("Holiday", EventTime.AllDay(today, today.plus(1, DateTimeUnit.DAY))),
            event("Standup", EventTime.Timed(LATE_IN_LA - 2.hours, LATE_IN_LA - 1.hours))
        )
        val state = lockInState(evening, emptySet(), CalendarSnapshot.Connected(events))
        assertEquals(listOf("Holiday"), state.meetings?.map { it.title })
    }

    private fun event(title: String, time: EventTime) = EventItem(
        id = EventId(title),
        calendarId = CalendarId("me"),
        title = title,
        time = time,
        type = EventType.DEFAULT,
        response = EventResponse.ACCEPTED
    )

    @Test
    fun onlyTheEndOfARitualIsSaved() = runDay {
        val results = mutableListOf<CommandResult>()
        backgroundScope.launch { quests.results.collect(results::add) }
        val lockIn = openLockIn()
        lockIn.appear()
        time += 25.seconds
        lockIn.disappear()
        time += 20.minutes
        lockIn.appear()
        time += 15.seconds
        assertEquals(emptyList(), results)

        lockIn.finish()
        runCurrent()

        val saved = assertIs<CommandResult.Saved>(results.single())
        assertEquals(Command.FinishRitual(Ritual.LOCK_IN, 40), saved.decision.command)
        assertEquals(day.now.today, quests.snapshots.first().state.day.lastLockInDate)
    }

    @Test
    fun wrapUpShowsTodayAndTomorrow() = runDay {
        val wrapUp = WrapUpViewModel(quests, time, main)
        backgroundScope.launch { wrapUp.state.collect() }
        runCurrent()

        val state = assertNotNull(wrapUp.state.value)
        assertEquals(listOf("Pay electricity bill"), state.done.titles())
        assertEquals(4, state.open.size)
        assertEquals(listOf(Tier.MAIN, Tier.MAIN, Tier.SIDE, Tier.SIDE), state.open.map { it.tier })
        assertEquals(listOf("Fly to Goa"), state.tomorrow.titles())
        assertEquals(
            setOf("Submit visa form", "Finish Q4 planning doc", "Reply to CA about taxes"),
            state.onTheWayToMain.map { it.value }.toSet()
        )
    }

    private companion object {
        val LATE_IN_LA = Instant.parse("2026-12-25T02:00:00Z")
    }
}
