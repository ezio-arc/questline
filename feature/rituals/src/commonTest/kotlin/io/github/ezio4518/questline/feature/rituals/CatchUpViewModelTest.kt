package io.github.ezio4518.questline.feature.rituals

import io.github.ezio4518.questline.core.data.Quests
import io.github.ezio4518.questline.core.data.Surface
import io.github.ezio4518.questline.core.model.AppSettings
import io.github.ezio4518.questline.core.model.Rank
import io.github.ezio4518.questline.core.model.RepeatRule
import io.github.ezio4518.questline.core.model.Settings
import io.github.ezio4518.questline.core.model.Task
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.model.Tier
import io.github.ezio4518.questline.core.rules.Command
import io.github.ezio4518.questline.core.rules.Occurrences
import io.github.ezio4518.questline.core.rules.State
import io.github.ezio4518.questline.core.rules.parseQuickAdd
import io.github.ezio4518.questline.core.rules.toNewTask
import io.github.ezio4518.questline.core.testing.FakeClock
import io.github.ezio4518.questline.core.testing.InMemorySettingsRepository
import io.github.ezio4518.questline.core.testing.InMemoryTaskRepository
import io.github.ezio4518.questline.core.testing.testQuests
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class CatchUpViewModelTest {
    private val main = StandardTestDispatcher()
    private val clock = FakeClock(Instant.parse("2026-12-24T10:00:00Z"))
    private lateinit var quests: Quests
    private lateinit var missed: MissedDays
    private val repository = InMemoryTaskRepository()
    private val shown = mutableListOf<Pair<Int?, Int>>()

    @BeforeTest
    fun setMain() = Dispatchers.setMain(main)

    @AfterTest
    fun resetMain() = Dispatchers.resetMain()

    /** Two tasks for Thursday and one for Friday, and then nobody opens the app for [days]. */
    private fun runAfter(
        days: Int,
        settings: AppSettings = AppSettings(),
        test: suspend TestScope.() -> Unit
    ) = runTest(main) {
        quests = testQuests(
            repository,
            backgroundScope,
            clock,
            settings = InMemorySettingsRepository(settings)
        )
        missed = MissedDays(quests)
        missed.startIn(backgroundScope)
        quests.send(Command.OpenApp)
        for (typed in listOf("Gym", "File taxes !", "Call mum tmrw")) {
            quests.send(Command.Add(parseQuickAdd(typed, quests.today()).toNewTask()))
        }
        clock.instant += days.days
        quests.send(Command.OpenApp)
        runCurrent()
        test()
    }

    private fun TestScope.open(): CatchUpViewModel {
        val viewModel =
            CatchUpViewModel(quests, missed, { days, tasks -> shown += days to tasks }, main)
        backgroundScope.launch { viewModel.state.collect() }
        runCurrent()
        return viewModel
    }

    private val CatchUpViewModel.titles
        get() = assertNotNull(state.value).days.associate { day ->
            day.key.toString() to day.tasks.map { it.title }
        }

    private suspend fun tasks() = quests.snapshots.first().state.tasks

    private suspend fun id(title: String): TaskId = tasks().single { it.title == title }.id

    @Test
    fun oneMissedDayIsNothingSpecial() = runAfter(days = 2) {
        assertNull(missed.tasksByDay.value)
    }

    /** The rollover sent it to the Vault. */
    @Test
    fun anOldBonusTaskAloneOpensNothing() = runTest(main) {
        val bonus = Task(
            id = TaskId("bonus"),
            title = "Sort photos",
            tier = Tier.BONUS,
            rank = Rank("i"),
            createdAt = clock.instant,
            plannedDate = LocalDate(2026, 12, 24),
            untouchedDays = 2
        )
        val tasks = InMemoryTaskRepository(State(tasks = listOf(bonus)))
        quests = testQuests(tasks, backgroundScope, clock)
        missed = MissedDays(quests)
        missed.startIn(backgroundScope)
        quests.send(Command.OpenApp)
        clock.instant += 5.days
        quests.send(Command.OpenApp)
        runCurrent()

        assertNull(tasks.state.value.tasks.single().plannedDate)
        assertNull(missed.tasksByDay.value)
    }

    @Test
    fun whatWasSortedOutInThePanelOpensNothing() = runAfter(days = 5) {
        assertNotNull(missed.tasksByDay.value)
        for (task in tasks()) quests.send(Command.SendToVault(task.id), Surface.PANEL)
        runCurrent()
        assertNull(missed.tasksByDay.value)
    }

    @Test
    fun onTheScreenItStaysUntilTheUserClosesIt() = runAfter(days = 5) {
        open().shown()
        for (task in tasks()) quests.send(Command.SendToVault(task.id))
        runCurrent()
        assertNotNull(missed.tasksByDay.value)
    }

    @Test
    fun theTasksStandBelowTheirOldDays() = runAfter(days = 5) {
        val expected = mapOf(
            "2026-12-24" to listOf("File taxes", "Gym"),
            "2026-12-25" to listOf("Call mum")
        )
        assertEquals(expected, open().titles)
    }

    @Test
    fun itIsCountedOnceAndOnlyWhenTheUserSeesIt() = runAfter(days = 5) {
        val catchUp = open()
        assertEquals(emptyList(), shown)

        catchUp.shown()
        catchUp.shown()
        runCurrent()

        assertEquals(listOf<Pair<Int?, Int>>(4 to 3), shown)
    }

    @Test
    fun itIsAlsoCountedWhenNobodyKnowsHowManyDaysItWere() = runAfter(days = 5) {
        val day = repository.state.value.day.copy(lastActiveDate = null)
        val old = repository.state.value.tasks.map { it.copy(plannedDate = MONTH_AGO) }
        repository.state.value = State(tasks = old, day = day.copy(lastRolloverDate = null))
        quests.send(Command.OpenApp)

        open().shown()
        runCurrent()

        assertEquals(listOf<Pair<Int?, Int>>(null to 3), shown)
    }

    @Test
    fun theListIsGoneOnTheNextDay() = runAfter(days = 5) {
        clock.instant += 12.hours
        advanceTimeBy(1.minutes)
        assertNotNull(missed.tasksByDay.value)

        clock.instant += 12.hours
        advanceTimeBy(1.minutes)
        assertNull(missed.tasksByDay.value)
    }

    @Test
    fun aDecisionTakesATaskOutOfTheList() = runAfter(days = 5) {
        val catchUp = open()
        quests.send(Command.SendToVault(id("Gym")))
        quests.send(Command.Push(id("Call mum")))
        quests.send(Command.Complete(id("File taxes")))
        runCurrent()
        assertEquals(mapOf("2026-12-24" to listOf("File taxes")), catchUp.titles)
        assertEquals(true, catchUp.state.value?.isDecided)
    }

    @Test
    fun theTasksStayOnThePageWhileItLeaves() = runAfter(days = 5) {
        val catchUp = open()
        val before = catchUp.titles

        catchUp.sendAllToVault()
        runCurrent()

        assertNull(missed.tasksByDay.value)
        assertEquals(before, catchUp.titles)
    }

    @Test
    fun aFailureKeepsThePageAndItsButtons() = runAfter(days = 5) {
        val catchUp = open()
        repository.beforeSaving = { error("disk full") }
        catchUp.sendAllToVault()
        runCurrent()
        assertNotNull(missed.tasksByDay.value)

        repository.beforeSaving = {}
        catchUp.sendAllToVault()
        runCurrent()
        assertNull(missed.tasksByDay.value)
        assertEquals(listOf(null, null, null), tasks().map { it.plannedDate })
    }

    @Test
    fun allCanMoveWithoutAnAutomaticRollover() = runAfter(
        days = 5,
        settings = AppSettings(rules = Settings(autoRollover = false))
    ) {
        assertEquals(
            setOf("2026-12-24", "2026-12-25"),
            tasks().map { it.plannedDate.toString() }.toSet()
        )
        open().moveAllToToday()
        runCurrent()
        assertNull(missed.tasksByDay.value)
        assertEquals(setOf(quests.today()), tasks().map { it.plannedDate }.toSet())
    }

    @Test
    fun allCanGoToTheVaultAtOnce() = runAfter(days = 5) {
        open().sendAllToVault()
        runCurrent()
        assertNull(missed.tasksByDay.value)
        assertEquals(listOf(null, null, null), tasks().map { it.plannedDate })
    }

    /** The rollover brought them along already, and one gap is one push. */
    @Test
    fun allCanStayToday() = runAfter(days = 5) {
        open().moveAllToToday()
        runCurrent()
        assertNull(missed.tasksByDay.value)
        assertEquals(setOf(quests.today()), tasks().map { it.plannedDate }.toSet())
        assertEquals(listOf(1, 1, 1), tasks().map { it.pushCount })
    }

    private companion object {
        val MONTH_AGO = LocalDate(2026, 11, 24)
    }

    @Test
    fun repeatingTasksAskWhichOnesBeforeAllGoToTheVault() = runAfter(days = 5) {
        val everyDay = RepeatRule(DayOfWeek.entries.toSet())
        quests.send(Command.Edit(id("Gym")) { it.copy(repeatRule = everyDay) })
        val catchUp = open()

        catchUp.sendAllToVault()
        runCurrent()
        assertEquals(true, catchUp.asksWhich.value)
        assertEquals(emptyList(), tasks().filter { it.plannedDate == null })

        catchUp.keepAll()
        assertEquals(false, catchUp.asksWhich.value)
        assertNotNull(missed.tasksByDay.value)

        catchUp.sendAllToVault(Occurrences.ONLY_THIS)
        runCurrent()
        assertNull(missed.tasksByDay.value)
        assertEquals(
            setOf("Gym", "File taxes", "Call mum"),
            tasks().filter { it.plannedDate == null }.map { it.title }.toSet()
        )
        assertEquals("Gym", tasks().single { it.plannedDate != null }.title)
    }
}
