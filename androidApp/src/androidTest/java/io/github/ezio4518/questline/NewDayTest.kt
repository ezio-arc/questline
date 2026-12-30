package io.github.ezio4518.questline

import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import io.github.ezio4518.questline.core.data.Quests
import io.github.ezio4518.questline.core.data.TaskRepository
import io.github.ezio4518.questline.core.model.DayState
import io.github.ezio4518.questline.core.rules.SaveDay
import kotlin.time.Clock
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.minus
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.koin.core.context.GlobalContext

private const val VISA = "Submit visa form"

class NewDayTest {
    @get:Rule(order = 0)
    val data = SampleTasks()

    @get:Rule(order = 1)
    val app = createEmptyComposeRule()

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val quests: Quests get() = GlobalContext.get().get()

    private fun task() = runBlocking {
        quests.snapshots.first().state.tasks.single { it.title == VISA }
    }

    @Test
    fun openingTheAppBringsTheTasksOfYesterdayAlong() {
        val today = runBlocking { quests.today() }
        val yesterday = today.minus(1, DateTimeUnit.DAY)
        data.changeTo(VISA) { copy(plannedDate = yesterday) }
        runBlocking {
            GlobalContext.get().get<TaskRepository>().save(
                listOf(SaveDay(DayState(yesterday, yesterday))),
                Clock.System.now()
            )
        }

        ActivityScenario.launch<MainActivity>(Intent(context, MainActivity::class.java)).use {
            app.waitUntil(5_000) { task().plannedDate == today }
            assertEquals(1, task().pushCount)
        }
    }
}
