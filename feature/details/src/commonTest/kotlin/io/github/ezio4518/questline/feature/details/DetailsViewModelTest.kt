package io.github.ezio4518.questline.feature.details

import androidx.lifecycle.viewModelScope
import io.github.ezio4518.questline.core.data.Quests
import io.github.ezio4518.questline.core.data.SettingsRepository
import io.github.ezio4518.questline.core.data.TaskRepository
import io.github.ezio4518.questline.core.model.AppSettings
import io.github.ezio4518.questline.core.model.Settings
import io.github.ezio4518.questline.core.model.Tier
import io.github.ezio4518.questline.core.rules.AppDay
import io.github.ezio4518.questline.core.rules.Command
import io.github.ezio4518.questline.core.rules.NewTask
import io.github.ezio4518.questline.core.rules.TaskDetails
import io.github.ezio4518.questline.core.testing.FakeClock
import io.github.ezio4518.questline.core.testing.InMemorySettingsRepository
import io.github.ezio4518.questline.core.testing.InMemoryTaskRepository
import io.github.ezio4518.questline.core.testing.testQuests
import io.github.ezio4518.questline.feature.components.Place
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.plus

@OptIn(ExperimentalCoroutinesApi::class)
class DetailsViewModelTest {
    private val main = StandardTestDispatcher()
    private val today = LocalDate(2026, 12, 24)
    private val clock = FakeClock(Instant.parse("2026-12-24T10:00:00Z"))
    private lateinit var quests: Quests

    @BeforeTest
    fun setMain() = Dispatchers.setMain(main)

    @AfterTest
    fun resetMain() = Dispatchers.resetMain()

    private suspend fun TestScope.openVisaForm(
        repository: TaskRepository = InMemoryTaskRepository(),
        settings: SettingsRepository = InMemorySettingsRepository()
    ): DetailsViewModel {
        quests = testQuests(repository, backgroundScope, clock, settings = settings)
        quests.send(Command.OpenApp)
        quests.send(Command.Add(NewTask(TaskDetails("Visa form"), today, Tier.SIDE)))
        val viewModel =
            DetailsViewModel(quests.snapshots.first().state.tasks.single().id, quests, main)
        backgroundScope.launch { viewModel.state.collect() }
        runCurrent()
        return viewModel
    }

    private val DetailsViewModel.shown get() = assertIs<DetailsState.Shown>(state.value)

    @Test
    fun twoQuickEditsAreBothKept() = runTest(main) {
        val viewModel = openVisaForm()

        viewModel.edit { it.copy(notes = "Two photos") }
        viewModel.edit { it.copy(estimateMin = 30) }
        runCurrent()

        assertEquals(
            TaskDetails("Visa form", "Two photos", estimateMin = 30),
            viewModel.shown.details
        )
    }

    @Test
    fun theDayOfTheReminderStartsWhenTheUserSaid() = runTest(main) {
        val rules = Settings(dayBoundary = LocalTime(5, 30))
        val viewModel = openVisaForm(settings = InMemorySettingsRepository(AppSettings(rules)))
        assertEquals(AppDay(today, LocalTime(5, 30)), viewModel.shown.plannedDay)

        quests.send(Command.SendToVault(viewModel.shown.task.id))
        runCurrent()
        assertEquals(null, viewModel.shown.plannedDay)
    }

    /** "Save" and then back, faster than the phone reads its database. */
    @Test
    fun anEditIsKeptWhenTheScreenClosesRightAfterIt() = runTest(main) {
        val memory = InMemoryTaskRepository()
        val slow = object : TaskRepository by memory {
            override val state = memory.state.onEach { delay(100) }
        }
        val viewModel = openVisaForm(slow)
        // Like on the phone, where the first step of an edit doesn't wait for its turn.
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))

        viewModel.edit { it.copy(title = "Send visa form") }
        viewModel.viewModelScope.cancel()
        runCurrent()

        assertEquals("Send visa form", quests.snapshots.first().state.tasks.single().title)
    }

    @Test
    fun stepsAreAddedTickedAndRemoved() = runTest(main) {
        val viewModel = openVisaForm()

        viewModel.addStep(" Print it ")
        viewModel.addStep("Sign it")
        runCurrent()
        viewModel.tickStep(viewModel.shown.steps.first().id, done = true)
        viewModel.removeStep(viewModel.shown.steps.last().id)
        runCurrent()

        assertEquals(listOf("Print it" to true), viewModel.shown.steps.map { it.title to it.done })
    }

    @Test
    fun theLatestPushIsOnTopOfTheHistory() = runTest(main) {
        val viewModel = openVisaForm()

        quests.send(Command.Push(viewModel.shown.task.id))
        clock.instant += 1.days
        quests.send(Command.OpenApp)
        quests.send(Command.Push(viewModel.shown.task.id))
        runCurrent()

        val tomorrow = today.plus(1, DateTimeUnit.DAY)
        assertEquals(listOf(tomorrow, today), viewModel.shown.pushes.map { it.fromDate })
        assertEquals(Place.UPCOMING, viewModel.shown.task.place)
    }

    @Test
    fun aDeletedTaskIsGone() = runTest(main) {
        val viewModel = openVisaForm()

        quests.send(Command.Delete(viewModel.shown.task.id))
        runCurrent()
        assertEquals(DetailsState.Gone, viewModel.state.value)
    }

    @Test
    fun aTaskThatWasLetGoIsGone() = runTest(main) {
        val viewModel = openVisaForm()

        quests.send(Command.LetGo(viewModel.shown.task.id))
        runCurrent()
        assertEquals(DetailsState.Gone, viewModel.state.value)
    }

    @Test
    fun theTextStaysUntilItIsSaved() = runTest(main) {
        val phone = InMemoryTaskRepository()
        val viewModel = openVisaForm(phone)
        val heard = mutableListOf<String>()
        fun saveAll() {
            viewModel.edit(onSaved = { heard += "saved" }) { it.copy(notes = "Two photos") }
            viewModel.addStep("Print it", onFail = { heard += "failed" })
            runCurrent()
        }

        phone.beforeSaving = { error("No room") }
        saveAll()
        assertEquals(listOf("failed"), heard)

        phone.beforeSaving = {}
        saveAll()
        assertEquals(listOf("failed", "saved"), heard)
    }

    @Test
    fun anEstimateFromQuickAddIsOnTheList() {
        assertEquals(listOf(null, 5, 10, 15, 25, 30), estimatesWith(25).take(6))
        assertEquals(estimatesWith(null), estimatesWith(30))
    }
}
