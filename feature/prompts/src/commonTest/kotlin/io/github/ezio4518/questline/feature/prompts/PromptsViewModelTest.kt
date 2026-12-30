package io.github.ezio4518.questline.feature.prompts

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import io.github.ezio4518.questline.core.data.Quests
import io.github.ezio4518.questline.core.data.Surface
import io.github.ezio4518.questline.core.model.EventDay
import io.github.ezio4518.questline.core.model.EventId
import io.github.ezio4518.questline.core.model.EventLink
import io.github.ezio4518.questline.core.model.EventTime
import io.github.ezio4518.questline.core.model.Outcome
import io.github.ezio4518.questline.core.model.Rank
import io.github.ezio4518.questline.core.model.RepeatRule
import io.github.ezio4518.questline.core.model.Task
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.model.TaskStatus
import io.github.ezio4518.questline.core.model.Tier
import io.github.ezio4518.questline.core.model.day
import io.github.ezio4518.questline.core.rules.Command
import io.github.ezio4518.questline.core.rules.NewTask
import io.github.ezio4518.questline.core.rules.Occurrences
import io.github.ezio4518.questline.core.rules.State
import io.github.ezio4518.questline.core.rules.TaskDetails
import io.github.ezio4518.questline.core.testing.FakeClock
import io.github.ezio4518.questline.core.testing.InMemoryTaskRepository
import io.github.ezio4518.questline.core.testing.testQuests
import io.github.ezio4518.questline.core.words.CalendarTexts
import io.github.ezio4518.questline.core.words.DetailsTexts
import io.github.ezio4518.questline.core.words.GenZWords
import io.github.ezio4518.questline.feature.components.Cheer
import io.github.ezio4518.questline.feature.components.Direction
import io.github.ezio4518.questline.feature.components.EventHours
import io.github.ezio4518.questline.feature.components.MeetingState
import io.github.ezio4518.questline.feature.components.TaskAction
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

private val NOON = Instant.parse("2026-12-25T12:00:00Z")
private val TODAY = LocalDate(2026, 12, 25)
private val TOMORROW = LocalDate(2026, 12, 26)
private val ID = TaskId("gym")
private val MEETING = meeting("Design review")

private fun meeting(title: String) = MeetingState(
    link = EventLink(EventId("7"), NOON, NOON),
    hours = EventHours(EventTime.Timed(NOON, NOON), TOMORROW, TimeZone.UTC),
    title = title
)

@OptIn(ExperimentalCoroutinesApi::class)
class PromptsViewModelTest {
    private val main = StandardTestDispatcher()
    private val gym = Task(ID, "Gym", Tier.SIDE, Rank("i"), NOON, plannedDate = TODAY)
    private lateinit var repository: InMemoryTaskRepository
    private lateinit var quests: Quests
    private lateinit var viewModel: PromptsViewModel

    @BeforeTest
    fun setMain() = Dispatchers.setMain(main)

    @AfterTest
    fun resetMain() = Dispatchers.resetMain()

    /** An open question waits for its end, and without a last closeApp a test would never end. */
    private fun runPrompts(test: suspend TestScope.() -> Unit) = runTest(main) {
        try {
            test()
        } finally {
            closeApp()
        }
    }

    private fun closeApp() {
        if (::viewModel.isInitialized) viewModel.viewModelScope.cancel()
    }

    private fun TestScope.start(task: Task, saved: SavedStateHandle = SavedStateHandle()) {
        closeApp()
        repository = InMemoryTaskRepository(State(tasks = listOf(task)))
        quests = testQuests(repository, backgroundScope, FakeClock(NOON))
        viewModel = PromptsViewModel(quests, saved, Surface.APP, main)
        backgroundScope.launch { viewModel.prompt.collect() }
        runCurrent()
    }

    private fun TestScope.act(action: TaskAction) {
        viewModel.act(action)
        runCurrent()
    }

    private val task: Task get() = repository.state.value.tasks.single()
    private val text: String? get() = viewModel.message.value?.text?.invoke(GenZWords)

    private fun TestScope.undo() {
        viewModel.undo(assertNotNull(viewModel.message.value))
        runCurrent()
    }

    @Test
    fun aPushSaysWhatHappenedAndCanBeTakenBack() = runPrompts {
        start(gym)

        act(TaskAction.Push(ID))
        assertEquals("↻1 Snoozed 😴", text)
        assertEquals(TOMORROW, task.plannedDate)

        undo()
        assertEquals(gym, task)
        assertNull(viewModel.message.value)
    }

    @Test
    fun undoIsGoneOnceItWouldTakeBackALaterChange() = runPrompts {
        start(gym)
        act(TaskAction.Push(ID))

        quests.send(Command.Edit(ID) { it.copy(estimateMin = 30) })
        runCurrent()

        assertNull(viewModel.message.value)
        assertEquals(30, task.estimateMin)
    }

    @Test
    fun whatAnotherSurfaceDidIsNotAnnounced() = runPrompts {
        start(gym)

        quests.send(Command.Push(ID), Surface.PANEL)
        runCurrent()

        assertEquals(TOMORROW, task.plannedDate)
        assertNull(viewModel.message.value)
    }

    @Test
    fun undoIsAlsoGoneWhenAnotherSurfaceChangedTheTask() = runPrompts {
        start(gym)
        act(TaskAction.Push(ID))

        quests.send(Command.SendToVault(ID), Surface.PANEL)
        runCurrent()

        assertNull(viewModel.message.value)
        assertNull(task.plannedDate)
    }

    @Test
    fun undoStaysAfterAChangeOfSomethingElse() = runPrompts {
        start(gym)
        act(TaskAction.Push(ID))

        quests.send(Command.AddItem(ID, "Shoes"))
        runCurrent()
        assertEquals("↻1 Snoozed 😴", text)

        undo()
        assertEquals(gym, task)
    }

    @Test
    fun theSecondPushSaysThatTheTaskWentUp() = runPrompts {
        start(gym.copy(pushCount = 1))

        act(TaskAction.Push(ID))

        assertEquals("↻2 Ghosting it 👀 · now in Main Quest", text)
        val aloud = viewModel.message.value?.aloud?.invoke(GenZWords)
        assertEquals("Pushed 2 times, now in Main Quest", aloud)
    }

    @Test
    fun aTickAndAnUntickAreTwoThings() = runPrompts {
        start(gym)

        act(TaskAction.ChangeDone(ID, done = true))
        assertIs<TaskStatus.Done>(task.status)

        act(TaskAction.ChangeDone(ID, done = false))
        assertEquals(TaskStatus.Open, task.status)
    }

    @Test
    fun anotherTierIsSaidAndCanBeTakenBack() = runPrompts {
        val bonus = gym.copy(tier = Tier.BONUS, pushCount = 2)
        start(bonus)

        act(TaskAction.Move(ID, Tier.MAIN))
        assertEquals(Tier.MAIN, task.tier)
        assertEquals("Moved to Main Quest", text)

        undo()
        assertEquals(bonus, task)

        act(TaskAction.Move(ID, Tier.BONUS))
        assertNull(viewModel.message.value)
    }

    @Test
    fun anOpenTaskIsStillOpenAfterTheSystemClosedTheApp() = runPrompts {
        val saved = SavedStateHandle()
        start(gym, saved)
        act(TaskAction.Open(ID))
        assertEquals(ID.value, viewModel.openTask.value)

        start(gym, saved)
        assertEquals(ID.value, viewModel.openTask.value)

        viewModel.closeTask()
        assertNull(viewModel.openTask.value)
    }

    @Test
    fun aRemovedStepComesBackWithUndo() = runPrompts {
        start(gym)
        quests.send(Command.AddItem(ID, "Shoes"))
        val steps = repository.state.value.checklist

        quests.send(Command.RemoveItem(steps.single().id))
        runCurrent()
        assertEquals(emptyList(), repository.state.value.checklist)

        undo()
        assertEquals(steps, repository.state.value.checklist)
    }

    @Test
    fun aQuestionIsOverOnceItsTaskIsDoneElsewhere() = runPrompts {
        start(gym.copy(tier = Tier.MAIN))
        for (question in listOf(TaskAction.Push(ID), TaskAction.PickDate(ID))) {
            act(question)
            assertNotNull(viewModel.prompt.value)

            quests.send(Command.Complete(ID), Surface.PANEL)
            runCurrent()
            assertNull(viewModel.prompt.value)

            quests.send(Command.Reopen(ID), Surface.PANEL)
            runCurrent()
            assertNull(viewModel.prompt.value)
        }
    }

    @Test
    fun aTaskWithoutADayIsNoLongerAskedToBePushed() = runPrompts {
        start(gym.copy(tier = Tier.MAIN))
        act(TaskAction.Push(ID))

        quests.send(Command.SendToVault(ID), Surface.PANEL)
        runCurrent()

        assertNull(viewModel.prompt.value)
    }

    @Test
    fun aMainQuestIsPushedOnlyAfterAYes() = runPrompts {
        start(gym.copy(tier = Tier.MAIN))

        act(TaskAction.Push(ID))
        assertEquals(Prompt.ConfirmPush(ID, "Gym"), viewModel.prompt.value)
        assertEquals(TODAY, task.plannedDate)

        viewModel.answer(PromptAnswer.Close)
        runCurrent()
        assertNull(viewModel.prompt.value)
        assertEquals(TODAY, task.plannedDate)

        act(TaskAction.Push(ID))
        viewModel.answer(PromptAnswer.Push(ID))
        runCurrent()
        assertNull(viewModel.prompt.value)
        assertEquals(TOMORROW, task.plannedDate)
    }

    @Test
    fun aQuestionComesBackAfterTheSystemClosedTheApp() = runPrompts {
        val saved = SavedStateHandle()
        start(gym.copy(tier = Tier.MAIN), saved)
        act(TaskAction.Push(ID))

        start(gym.copy(tier = Tier.MAIN), saved)

        assertEquals(Prompt.ConfirmPush(ID, "Gym"), viewModel.prompt.value)
    }

    @Test
    fun theThirdPushOpensFinalBossWhichOnlyAChoiceCloses() = runPrompts {
        start(gym.copy(pushCount = 2))

        act(TaskAction.Push(ID))
        assertIs<Prompt.FinalBoss>(viewModel.prompt.value)
        assertNull(viewModel.message.value)

        viewModel.answer(PromptAnswer.Close)
        runCurrent()
        assertIs<Prompt.FinalBoss>(viewModel.prompt.value)

        viewModel.answer(PromptAnswer.Choose(ID, FinalBossChoice.DO_IT_TODAY))
        runCurrent()
        assertNull(viewModel.prompt.value)
        assertEquals(Tier.MAIN, task.tier)
    }

    @Test
    fun closingTheCalendarLeadsBackToFinalBoss() = runPrompts {
        start(gym.copy(pushCount = 3, needsDecision = true))

        viewModel.answer(PromptAnswer.Choose(ID, FinalBossChoice.PICK_DATE))
        runCurrent()
        assertEquals(Prompt.PickDate(ID, TODAY, TODAY), viewModel.prompt.value)

        viewModel.answer(PromptAnswer.Close)
        runCurrent()
        assertIs<Prompt.FinalBoss>(viewModel.prompt.value)

        viewModel.answer(PromptAnswer.Choose(ID, FinalBossChoice.PICK_DATE))
        viewModel.answer(PromptAnswer.Date(ID, TOMORROW))
        runCurrent()
        assertNull(viewModel.prompt.value)
        assertEquals("Moved to tomorrow", text)
        assertEquals(0, task.pushCount)
    }

    @Test
    fun lettingGoClosesTheTask() = runPrompts {
        start(gym.copy(pushCount = 3, needsDecision = true))

        viewModel.answer(PromptAnswer.Choose(ID, FinalBossChoice.LET_GO))
        runCurrent()

        assertIs<TaskStatus.Dropped>(task.status)
        assertNull(viewModel.prompt.value)
        assertEquals("Let it go", text)
    }

    @Test
    fun theVaultAndBack() = runPrompts {
        start(gym)

        act(TaskAction.SendToVault(ID))
        assertEquals("Moved to The Vault", text)
        assertNull(task.plannedDate)

        act(TaskAction.PlanToday(ID))
        assertEquals("Moved to today", text)
        assertEquals(TODAY, task.plannedDate)
    }

    @Test
    fun aDeletedTaskComesBackWithUndo() = runPrompts {
        start(gym)

        act(TaskAction.Delete(ID))
        assertEquals("Deleted", text)
        assertEquals(emptyList(), repository.state.value.tasks)

        undo()
        assertEquals(gym, task)
    }

    @Test
    fun anAddedTaskSaysWhereItIs() = runPrompts {
        start(gym)
        suspend fun add(title: String, day: LocalDate?) {
            quests.send(Command.Add(NewTask(TaskDetails(title), day)))
            runCurrent()
        }

        add("Today", TODAY)
        assertEquals("Added to today", text)
        add("Friday", LocalDate(2027, 1, 1))
        assertEquals("Added to Fri 1 Jan", text)
        add("Some day", null)
        assertEquals("Added to The Vault", text)
        add(" ", TODAY)
        assertEquals("A title can't be empty", text)
    }

    @Test
    fun aScreenCanSayWhatItDidAndTakeItBack() = runPrompts {
        var undone = 0
        start(gym)
        viewModel.say(Message(undo = null, onUndo = { undone++ }) { "Dismissed PLAT-1" })
        undo()
        assertEquals(1, undone)
        assertNull(viewModel.message.value)
    }

    @Test
    fun aFailureIsNotKeptFromTheUser() = runPrompts {
        start(gym)
        repository.beforeSaving = { error("disk full") }

        act(TaskAction.ChangeDone(ID, done = true))

        assertEquals(GenZWords.notSaved, text)
        assertEquals(TaskStatus.Open, task.status)
    }

    /** A notification has no place to say it. */
    @Test
    fun theAppTellsOfAFailureThatNobodyElseCanTell() = runPrompts {
        start(gym)
        repository.beforeSaving = { error("disk full") }

        quests.send(Command.Complete(ID), Surface.PANEL)
        runCurrent()
        assertNull(viewModel.message.value)

        quests.send(Command.Complete(ID), Surface.NOTIFICATION)
        runCurrent()
        assertEquals(GenZWords.notSaved, text)
    }

    @Test
    fun anOldTimerLeavesANewMessageAlone() = runPrompts {
        start(gym)
        act(TaskAction.ChangeDone(ID, done = true))
        val old = assertNotNull(viewModel.message.value)
        act(TaskAction.Duplicate(ID))

        viewModel.forget(old)

        assertEquals("Duplicated", text)
    }

    @Test
    fun aFinishedTaskIsCelebratedByItsName() = runPrompts {
        start(gym.copy(tier = Tier.MAIN))
        val cheers = mutableListOf<Cheer>()
        backgroundScope.launch { viewModel.cheers.toList(cheers) }
        runCurrent()

        act(TaskAction.ChangeDone(ID, done = true))

        assertEquals(listOf(Cheer(ID, Outcome.ON_TIME, isSweep = true)), cheers)
        assertEquals(GenZWords.cleanSweep, text)
        assertEquals("Gym", viewModel.message.value?.finished)

        act(TaskAction.ChangeDone(ID, done = false))
        assertEquals(1, cheers.size)
    }

    @Test
    fun aStepWithoutADragSaysWhereTheTaskIsNow() = runPrompts {
        start(gym)
        quests.send(Command.Duplicate(ID))
        runCurrent()
        fun order() = repository.state.value.tasks.sortedBy { it.rank }.map { it.id }
        val other = order().first { it != ID }

        viewModel.forget(assertNotNull(viewModel.message.value))

        act(TaskAction.Move(ID, Tier.SIDE, below = null))
        assertNull(text)
        act(TaskAction.Move(ID, Tier.SIDE, below = other, Direction.DOWN))
        assertEquals("Now 2 of 2", text)

        undo()
        assertEquals(ID, order().first())
    }

    @Test
    fun anEditThatLosesThePushCountCanBeTakenBack() = runPrompts {
        val pushed = gym.copy(pushCount = 2, overdue = true)
        start(pushed)
        quests.send(Command.Edit(ID) { it.copy(estimateMin = 30) })
        runCurrent()
        assertNull(text)

        val daily = RepeatRule(DayOfWeek.entries.toSet())
        quests.send(Command.Edit(ID) { it.copy(repeatRule = daily) })
        runCurrent()
        assertEquals(DetailsTexts.COUNT_IS_GONE, text)
        assertEquals(0, task.pushCount)

        undo()
        assertEquals(2, task.pushCount)
        assertNull(task.repeatRule)
    }

    @Test
    fun whatAnotherSurfaceFinishedIsNotCelebratedHere() = runPrompts {
        start(gym)
        val cheers = mutableListOf<Cheer>()
        backgroundScope.launch { viewModel.cheers.toList(cheers) }
        runCurrent()

        quests.send(Command.Complete(ID), Surface.PANEL)
        runCurrent()

        assertEquals(emptyList(), cheers)
    }

    @Test
    fun aDoubleTapOnAMeetingMakesOneTask() = runPrompts {
        start(gym)
        val meeting = meeting("Pay rent")

        repeat(2) { viewModel.addTask(meeting, isPrep = false) }
        runCurrent()

        val added = repository.state.value.tasks.filter { it.linkedEventId == meeting.link.id }
        assertEquals(listOf("Pay rent"), added.map { it.title })
    }

    @Test
    fun aMeetingCanBeAddedAgainAfterUndo() = runPrompts {
        start(gym)
        val meeting = meeting("Pay rent")
        viewModel.addTask(meeting, isPrep = false)
        runCurrent()
        undo()
        assertEquals(listOf(gym), repository.state.value.tasks)

        viewModel.addTask(meeting, isPrep = false)
        runCurrent()
        assertEquals(2, repository.state.value.tasks.size)
    }

    @Test
    fun aSaveWithoutAChangeKeepsUndo() = runPrompts {
        start(gym)
        act(TaskAction.Push(ID))
        val pushed = viewModel.message.value

        quests.send(Command.Edit(ID) { it })
        runCurrent()
        assertEquals(pushed, viewModel.message.value)

        quests.send(Command.Edit(ID) { it.copy(title = "Gym at 6") })
        runCurrent()
        assertNull(viewModel.message.value)
    }

    @Test
    fun aMeetingThatCouldNotBeSavedCanBeAddedAgain() = runPrompts {
        start(gym)
        val meeting = meeting("Pay rent")
        repository.beforeSaving = { error("disk full") }
        viewModel.addTask(meeting, isPrep = false)
        runCurrent()

        repository.beforeSaving = {}
        viewModel.addTask(meeting, isPrep = false)
        runCurrent()

        assertEquals(2, repository.state.value.tasks.size)
    }

    @Test
    fun aPrepTaskIsAMainTaskOnTheDayOfTheMeeting() = runPrompts {
        start(gym)
        viewModel.addTask(MEETING, isPrep = true)
        runCurrent()

        val prep = repository.state.value.tasks.last()
        assertEquals("Prep: Design review", prep.title)
        assertEquals(TOMORROW, prep.plannedDate)
        assertEquals(Tier.MAIN, prep.tier)
        assertEquals(MEETING.link.id, prep.linkedEventId)

        undo()
        assertEquals(gym, task)
    }

    @Test
    fun aSecondPrepTaskIsNotAdded() = runPrompts {
        start(gym)
        repeat(2) { viewModel.addTask(MEETING, isPrep = true) }
        runCurrent()
        assertEquals(listOf(gym.title, "Prep: Design review"), titles())
        assertEquals("Added to tomorrow", text)

        viewModel.addTask(MEETING, isPrep = true)
        runCurrent()
        assertEquals(CalendarTexts.HAS_PREP, text)
        assertEquals(2, titles().size)

        quests.send(Command.Complete(repository.state.value.tasks.last().id))
        viewModel.addTask(MEETING, isPrep = true)
        runCurrent()
        assertEquals(3, titles().size)
    }

    @Test
    fun aMeetingTurnedIntoATaskIsASideTaskWithItsOwnTitle() = runPrompts {
        start(gym)
        viewModel.addTask(MEETING, isPrep = false)
        runCurrent()

        val added = repository.state.value.tasks.last()
        assertEquals(MEETING.title, added.title)
        assertEquals(Tier.SIDE, added.tier)
        assertEquals(MEETING.date, added.plannedDate)
        assertEquals(MEETING.link.id, added.linkedEventId)
    }

    @Test
    fun onlyUndoOfTheTaskInPlaceOfAMeetingAsksAgain() = runPrompts {
        start(gym)
        val askedAgain = mutableListOf<EventDay>()
        for (isPrep in listOf(true, false)) {
            viewModel.addTask(MEETING, isPrep)
            runCurrent()
            viewModel.undo(assertNotNull(viewModel.message.value), askedAgain::add)
            runCurrent()
            assertEquals(listOf(gym.title), titles())
        }
        assertEquals(listOf(MEETING.link.day), askedAgain)
    }

    @Test
    fun undoAsksAgainOnlyAboutItsOwnDayOfARepeatingMeeting() = runPrompts {
        start(gym)
        val next = MEETING.copy(
            link = MEETING.link.copy(start = NOON + 1.days, end = NOON + 1.days)
        )
        viewModel.addTask(MEETING, isPrep = false)
        runCurrent()
        viewModel.addTask(next, isPrep = false)
        runCurrent()

        val askedAgain = mutableListOf<EventDay>()
        viewModel.undo(assertNotNull(viewModel.message.value), askedAgain::add)
        runCurrent()
        assertEquals(listOf(next.link.day), askedAgain)

        viewModel.addTask(MEETING, isPrep = false)
        runCurrent()
        assertEquals(listOf(gym.title, MEETING.title), titles())
    }

    private fun titles() = repository.state.value.tasks.map { it.title }

    @Test
    fun aQuestionOfThePanelStaysOutOfTheApp() = runPrompts {
        start(gym.copy(tier = Tier.MAIN))
        quests.send(Command.Push(ID), Surface.PANEL)
        runCurrent()
        assertNull(viewModel.prompt.value)
    }

    private val daily get() = gym.copy(repeatRule = RepeatRule(DayOfWeek.entries.toSet()))
    private val question = Prompt.WhichOnes(ID, "Gym", WayOut.DELETE)

    @Test
    fun aRepeatingTaskAsksWhichOnesBeforeItLeaves() = runPrompts {
        start(daily)

        act(TaskAction.Delete(ID))
        assertEquals(question, viewModel.prompt.value)
        assertEquals(daily, task)
        assertNull(viewModel.message.value)

        viewModel.answer(PromptAnswer.Close)
        runCurrent()
        assertNull(viewModel.prompt.value)
        assertEquals(daily, task)
    }

    @Test
    fun aTaskThatDoesNotRepeatLeavesWithoutAQuestion() = runPrompts {
        start(gym)
        act(TaskAction.Delete(ID))
        assertNull(viewModel.prompt.value)
        assertEquals(emptyList(), repository.state.value.tasks)
    }

    @Test
    fun onlyThisOneClosesTheDetailsAndSaysWhenTheNextOneIs() = runPrompts {
        start(daily)
        act(TaskAction.Open(ID))
        act(TaskAction.Delete(ID))

        viewModel.answer(PromptAnswer.Leave(ID, WayOut.DELETE, Occurrences.ONLY_THIS))
        runCurrent()

        assertNull(viewModel.prompt.value)
        assertNull(viewModel.openTask.value)
        assertEquals(TOMORROW, task.plannedDate)
        assertEquals("Deleted. The next one is tomorrow", text)
        undo()
        assertEquals(daily, task)
    }

    @Test
    fun allOfThemEndsTheSeriesAndUndoBringsItBack() = runPrompts {
        for (wayOut in WayOut.entries) {
            start(daily)
            viewModel.answer(PromptAnswer.Leave(ID, wayOut, Occurrences.ALL))
            runCurrent()
            val isOver = repository.state.value.tasks.none {
                it.status == TaskStatus.Open && it.repeatRule != null
            }
            assertEquals(true, isOver, "$wayOut")

            undo()
            assertEquals(daily, task)
        }
    }

    @Test
    fun undoTakesBackTheOneForTheVaultAndItsNext() = runPrompts {
        start(daily)
        viewModel.answer(PromptAnswer.Leave(ID, WayOut.VAULT, Occurrences.ONLY_THIS))
        runCurrent()
        assertEquals(
            setOf(null, TOMORROW),
            repository.state.value.tasks.map { it.plannedDate }.toSet()
        )

        undo()
        assertEquals(daily, task)
    }

    @Test
    fun theQuestionIsStillThereAfterARestart() = runPrompts {
        val saved = SavedStateHandle()
        start(daily, saved)
        act(TaskAction.Delete(ID))
        start(daily, saved)
        assertEquals(question, viewModel.prompt.value)
    }

    @Test
    fun theQuestionGoesWithItsTask() = runPrompts {
        start(daily)
        act(TaskAction.Delete(ID))
        quests.send(Command.Delete(ID, Occurrences.ALL), Surface.PANEL)
        runCurrent()
        assertNull(viewModel.prompt.value)
    }

    @Test
    fun finalBossAsksWhichOnesTooAndComesBackWithoutAnAnswer() = runPrompts {
        start(daily.copy(pushCount = 3, needsDecision = true))
        assertIs<Prompt.FinalBoss>(viewModel.prompt.value)

        viewModel.answer(PromptAnswer.Choose(ID, FinalBossChoice.LET_GO))
        runCurrent()
        assertEquals(Prompt.WhichOnes(ID, "Gym", WayOut.LET_GO), viewModel.prompt.value)

        viewModel.answer(PromptAnswer.Close)
        runCurrent()
        assertIs<Prompt.FinalBoss>(viewModel.prompt.value)
    }
}
