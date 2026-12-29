package io.github.ezio4518.questline.feature.panel

import androidx.compose.runtime.BroadcastFrameClock
import io.github.ezio4518.questline.core.data.Surface
import io.github.ezio4518.questline.core.model.Area
import io.github.ezio4518.questline.core.model.CalendarSnapshot
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.rules.CopiedMessage
import io.github.ezio4518.questline.core.testing.FakeClock
import io.github.ezio4518.questline.core.testing.InMemoryTaskRepository
import io.github.ezio4518.questline.core.testing.testQuests
import io.github.ezio4518.questline.feature.components.QuickAddInput
import io.github.ezio4518.questline.feature.prompts.Prompt
import io.github.ezio4518.questline.feature.prompts.PromptAnswer
import io.github.ezio4518.questline.feature.today.TodayViewModel
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate

private const val LONG = 10_000_000_000L
private val TODAY = LocalDate(2026, 12, 24)
private val TYPED = QuickAddInput("pay rent")

@OptIn(ExperimentalCoroutinesApi::class)
class PanelStateTest {
    private val main = StandardTestDispatcher()
    private var isShown = false
    private var openings = 0
    private val panel = PanelState(onShownChange = { isShown = it }, onOpen = { openings++ })
    private val answers = mutableListOf<PromptAnswer>()

    @AfterTest
    fun resetMain() = Dispatchers.resetMain()

    private val isClosing get() = panel.goal?.openness == 0f

    private suspend fun TestScope.finishMove() {
        val frames = BroadcastFrameClock()
        val move = backgroundScope.launch(frames) { panel.moveTo(panel.goal!!) }
        for (time in listOf(0L, LONG, 2 * LONG)) {
            runCurrent()
            frames.sendFrame(time)
        }
        move.join()
    }

    @Test
    fun aTapBesideTheFormKeepsWhatIsTyped() {
        panel.open()
        panel.draft = TYPED
        panel.leaveForm(panel::close)
        assertEquals(TYPED, panel.draft)
        assertTrue(isClosing)
    }

    @Test
    fun lettersBeforeTheFieldIsThereStartATask() {
        panel.open()
        panel.cursor.listen()
        assertFalse(panel.type(" "))
        assertNull(panel.draft)
        listOf("a", " ", "b").forEach { assertTrue(panel.type(it)) }
        assertEquals("a b", panel.draft?.text)
    }

    @Test
    fun everyNewTaskStartsInTheAreaThatIsShown() {
        panel.open()
        panel.areas.area = Area.WORK
        assertEquals(Area.WORK, panel.newDraft().area)
        panel.type("a")
        assertEquals(Area.WORK, panel.draft?.read(TODAY)?.area)

        val message = CopiedMessage("Rent", listOf("#personal"), notes = "")
        val filled = panel.newDraft(QuickAddInput.of(message, TODAY))
        assertEquals(Area.PERSONAL, filled.read(TODAY).area)

        panel.hide()
        assertNull(panel.areas.area)
    }

    /** Or the space of a quick "a b" is Done for the task at the cursor. */
    @Test
    fun theRowsStopWithTheFirstLetter() {
        panel.open()
        panel.cursor.listen()
        panel.type("a")
        assertFalse(panel.cursor.isListening)
    }

    @Test
    fun aTapBesideAnEmptyFormClosesOnlyTheForm() {
        panel.open()
        panel.draft = QuickAddInput(" ")
        panel.leaveForm(panel::close)
        assertNull(panel.draft)
        assertTrue(panel.isOpen)
    }

    @Test
    fun closingKeepsOnlyADraftWithText() {
        panel.draft = QuickAddInput()
        panel.close()
        assertNull(panel.draft)
        panel.draft = TYPED
        panel.close()
        assertEquals(TYPED, panel.draft)
    }

    @Test
    fun closingKeepsADraftWithNotesAlone() {
        val notes = QuickAddInput(notes = "two photos")
        panel.draft = notes
        panel.close()
        assertEquals(notes, panel.draft)
    }

    @Test
    fun backAnswersAQuestionBeforeItTouchesTheDraft() {
        panel.open()
        panel.draft = TYPED
        panel.goBack(Prompt.ConfirmPush(TaskId("rent"), "Pay rent"), answers::add)
        assertEquals(listOf<PromptAnswer>(PromptAnswer.Close), answers)
        assertTrue(panel.isOpen)
        assertEquals(TYPED, panel.draft)
    }

    @Test
    fun backLeavesFinalBossOpenAndClosesThePanel() {
        panel.open()
        val boss = Prompt.FinalBoss(TaskId("rent"), "Pay rent", 3, since = null, TODAY)
        panel.goBack(boss, answers::add)
        assertTrue(answers.isEmpty())
        assertTrue(isClosing)
    }

    @Test
    fun backKeepsWhatIsTyped() {
        panel.open()
        panel.draft = TYPED
        panel.goBack(prompt = null, answers::add)
        assertEquals(TYPED, panel.draft)
        assertTrue(isClosing)
    }

    @Test
    fun aSwipeThatGoesBackIsNoNewOpening() {
        panel.open()
        panel.follow(0.9f)
        assertFalse(panel.isOpen)
        panel.stay()
        assertTrue(panel.isOpen)
        assertEquals(1, openings)
    }

    @Test
    fun theKeyboardComesEachTimeThePanelIsIn() = runTest {
        repeat(2) {
            panel.pull(0.5f)
            assertFalse(panel.isIn)
            panel.open()
            finishMove()
            assertTrue(panel.isIn)
        }
    }

    @Test
    fun aVisitEndsOnceThePanelIsOutOfSight() = runTest {
        panel.open()
        finishMove()
        panel.close()
        assertEquals(0, panel.visits)
        finishMove()
        assertEquals(1, panel.visits)
        assertFalse(isShown)
    }

    @Test
    fun hidingNeedsNoMove() {
        panel.open()
        panel.draft = TYPED
        panel.hide()
        assertFalse(isShown)
        assertEquals(0f, panel.openness)
        assertEquals(1, panel.visits)
        assertEquals(TYPED, panel.draft)
    }

    @Test
    fun theTextComesBackWhenItWasNotSaved() = runTest(main) {
        Dispatchers.setMain(main)
        val repository = InMemoryTaskRepository()
        val quests = testQuests(repository, backgroundScope, FakeClock(Instant.fromEpochSeconds(0)))
        val today = TodayViewModel(quests, flowOf(CalendarSnapshot.Off), Surface.PANEL, main)

        repository.beforeSaving = { error("The disk is full") }
        panel.draft = TYPED
        panel.add(TYPED.read(TODAY), today)
        assertNull(panel.draft)
        runCurrent()
        assertEquals(TYPED, panel.draft)

        repository.beforeSaving = {}
        panel.add(TYPED.read(TODAY), today)
        runCurrent()
        assertNull(panel.draft)
    }

    @Test
    fun aNewTaskOfAnotherAreaIsNotHidden() = runTest(main) {
        Dispatchers.setMain(main)
        val clock = FakeClock(Instant.fromEpochSeconds(0))
        val quests = testQuests(InMemoryTaskRepository(), backgroundScope, clock)
        val today = TodayViewModel(quests, flowOf(CalendarSnapshot.Off), Surface.PANEL, main)
        panel.areas.area = Area.WORK

        panel.add(panel.newDraft(TYPED).read(TODAY), today)
        assertEquals(Area.WORK, panel.areas.area)

        panel.add(TYPED.read(TODAY), today)
        assertNull(panel.areas.area)
    }
}
