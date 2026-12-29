package io.github.ezio4518.questline.feature.today

import io.github.ezio4518.questline.core.data.CommandResult
import io.github.ezio4518.questline.core.data.Quests
import io.github.ezio4518.questline.core.data.Surface
import io.github.ezio4518.questline.core.model.CalendarSnapshot
import io.github.ezio4518.questline.core.rules.parseQuickAdd
import io.github.ezio4518.questline.core.testing.FakeClock
import io.github.ezio4518.questline.core.testing.InMemoryTaskRepository
import io.github.ezio4518.questline.core.testing.testQuests
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class TodayViewModelTest {
    private val main = StandardTestDispatcher()
    private val now = sampleNow()
    private val repository = InMemoryTaskRepository(fakeState(now))
    private lateinit var quests: Quests

    @BeforeTest
    fun setMain() = Dispatchers.setMain(main)

    @AfterTest
    fun resetMain() = Dispatchers.resetMain()

    private fun TestScope.openViewModel(
        calendar: Flow<CalendarSnapshot> = flowOf(CalendarSnapshot.Off)
    ): TodayViewModel {
        quests = testQuests(repository, backgroundScope, FakeClock(now.instant), now.zone)
        val viewModel = TodayViewModel(quests, calendar, Surface.PANEL, main)
        backgroundScope.launch { viewModel.state.collect() }
        return viewModel
    }

    private val TodayViewModel.shown: TodayState get() = assertNotNull(state.value)

    @Test
    fun itIsEmptyUntilTheFirstRead() = runTest(main) {
        val viewModel = openViewModel()
        assertNull(viewModel.state.value)

        runCurrent()

        assertEquals(1, viewModel.shown.mainDone)
        assertEquals(4, viewModel.shown.mainTotal)
    }

    @Test
    fun anAddedTaskShowsUp() = runTest(main) {
        val viewModel = openViewModel()
        runCurrent()

        viewModel.add(parseQuickAdd("Call the bank !", now.today))
        runCurrent()

        assertEquals("Call the bank", viewModel.shown.tiers.first().tasks.last().title)
    }

    @Test
    fun anAddedTaskSaysWhichSurfaceItCameFrom() = runTest(main) {
        val viewModel = openViewModel()
        val results = mutableListOf<CommandResult>()
        backgroundScope.launch { quests.results.toList(results) }
        runCurrent()

        viewModel.add(parseQuickAdd("Call the bank", now.today))
        runCurrent()

        assertEquals(listOf(Surface.PANEL), results.map { it.surface })
    }

    @Test
    fun itWaitsForTheCalendarOnlyForAMoment() = runTest(main) {
        val events = MutableStateFlow<CalendarSnapshot>(CalendarSnapshot.Reading)
        val quick = openViewModel(events)
        advanceTimeBy(100.milliseconds)
        assertNull(quick.state.value)
        events.value = CalendarSnapshot.Connected(emptyList())
        runCurrent()
        assertNotNull(quick.shown.freeTime)

        val slow = openViewModel(flowOf(CalendarSnapshot.Reading))
        advanceTimeBy(1.seconds)
        assertNull(slow.shown.freeTime)
    }
}
