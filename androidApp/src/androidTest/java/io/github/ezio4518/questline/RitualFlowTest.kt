package io.github.ezio4518.questline

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelProvider
import androidx.test.espresso.Espresso.pressBack
import io.github.ezio4518.questline.core.data.Quests
import io.github.ezio4518.questline.core.data.SettingsRepository
import io.github.ezio4518.questline.core.data.TaskRepository
import io.github.ezio4518.questline.core.model.DayState
import io.github.ezio4518.questline.core.model.Ritual
import io.github.ezio4518.questline.core.model.Task
import io.github.ezio4518.questline.core.model.Tier
import io.github.ezio4518.questline.core.rules.Command
import io.github.ezio4518.questline.core.rules.SaveDay
import io.github.ezio4518.questline.feature.rituals.OpenRitual
import kotlin.time.Clock
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalTime
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.koin.core.context.GlobalContext

private const val VISA = "Submit visa form"
private const val WRAP_UP_CARD = "1 W today. 3 left, wrap up?"

/** The rituals above the tabs. When Today offers them is for the tests of the rules. */
class RitualFlowTest {
    @get:Rule(order = 0)
    val data = SampleTasks()

    @get:Rule(order = 1)
    val app = createAndroidComposeRule<MainActivity>()

    @Before
    fun waitForTheTasks() = app.waitForText(VISA)

    private fun open(ritual: Ritual) = app.runOnUiThread {
        ViewModelProvider(app.activity)[OpenRitual::class.java].show(ritual)
    }

    private val quests: Quests get() = GlobalContext.get().get()

    private fun state() = runBlocking { quests.snapshots.first().state }

    private fun day(): DayState = state().day

    private fun tasks(): List<Task> = state().tasks

    @Test
    fun goingBackFromLockInChangesNothing() {
        open(Ritual.LOCK_IN)
        app.waitForText("Let's go")
        app.turnThePhone()
        app.waitForText("Let's go")

        pressBack()

        app.waitForText("Add a quest…")
        assertNull(day().lastLockInDate)
    }

    @Test
    fun theCardLeadsToWrapUpWhereEachAnswerDoesWhatItSays() {
        for (title in listOf(VISA, "Plan the week", "Gym")) {
            data.changeTo(title) { copy(tier = Tier.SIDE) }
        }
        showWrapUpCard()
        app.waitForText(WRAP_UP_CARD)
        app.onNodeWithText(WRAP_UP_CARD).performClick()
        app.waitForText("Still open")
        waitUntilTheTabsAreGone()

        app.onAllNodesWithText("Push")[0].performClick()
        val tomorrow = runBlocking { quests.today() }.plus(1, DateTimeUnit.DAY)
        app.waitUntil(5_000) { tasks().count { it.plannedDate == tomorrow } == 1 }
        assertEquals(0, tasks().count { it.plannedDate == null })

        app.onAllNodesWithText("The Vault")[0].performClick()
        app.waitUntil(5_000) { tasks().count { it.plannedDate == null } == 1 }
        assertEquals(1, tasks().count { it.plannedDate == tomorrow })
    }

    @Test
    fun anAnswerInLockInMovesWhatYesterdayLeft() {
        data.changeTo("Gym") { copy(untouchedDays = 1) }
        open(Ritual.LOCK_IN)
        app.waitForText("Carried over")

        app.onNode(hasText("Side Quest") and hasClickAction()).performClick()

        app.waitUntil(5_000) { tasks().single { it.title == "Gym" }.tier == Tier.SIDE }
        app.waitUntil(5_000) {
            app.onAllNodesWithText("Carried over").fetchSemanticsNodes().isEmpty()
        }
    }

    /** The evening is three hours long, so with this night it starts together with the day. */
    private fun showWrapUpCard() = runBlocking {
        GlobalContext.get().get<SettingsRepository>().update {
            val rules = it.rules.copy(wake = LocalTime(6, 0), sleep = LocalTime(7, 0))
            it.copy(rules = rules)
        }
    }

    /** One of them has the name of an answer. */
    private fun waitUntilTheTabsAreGone() = app.waitUntil(5_000) {
        app.onAllNodesWithText("Upcoming").fetchSemanticsNodes().isEmpty()
    }

    @Test
    fun wrapUpEndsOnToday() {
        open(Ritual.WRAP_UP)
        app.waitForText("Still open")
        app.onNodeWithText("Done for today").performClick()

        app.waitForText("Add a quest…")
        app.waitUntil { day().lastWrapUpDate != null }
    }

    @Test
    fun afterDaysAwayCatchUpOpensByItself() {
        comeBackAfterDaysAway()
        app.waitForText("Catch-up")
        app.onNodeWithText("Send all to The Vault").performClick()

        app.waitForText("Moved to The Vault")
        app.onNodeWithText("Undo").performClick()
        app.waitForText("Gym")
        app.onNodeWithText("Add a quest…").assertIsDisplayed()
    }

    private fun comeBackAfterDaysAway() = runBlocking {
        val koin = GlobalContext.get()
        val before = koin.get<Quests>().today().minus(4, DateTimeUnit.DAY)
        data.changeTo("Gym") { copy(plannedDate = before) }
        val day = DayState(lastRolloverDate = before, lastActiveDate = before)
        koin.get<TaskRepository>().save(listOf(SaveDay(day)), Clock.System.now())
        koin.get<Quests>().send(Command.OpenApp)
    }
}
