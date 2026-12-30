package io.github.ezio4518.questline

import androidx.test.platform.app.InstrumentationRegistry
import io.github.ezio4518.questline.core.data.SettingsRepository
import io.github.ezio4518.questline.core.data.openStorage
import io.github.ezio4518.questline.core.model.AppSettings
import io.github.ezio4518.questline.core.model.Settings
import io.github.ezio4518.questline.core.model.Tier
import io.github.ezio4518.questline.core.rules.Command
import io.github.ezio4518.questline.core.rules.NewTask
import io.github.ezio4518.questline.core.rules.Now
import io.github.ezio4518.questline.core.rules.RuleContext
import io.github.ezio4518.questline.core.rules.TaskDetails
import java.util.UUID
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/** The database file on a real Android, with the SQLite that ships inside the app. */
class TaskRepositoryOnPhoneTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
        .applicationContext

    @Before
    @After
    fun startEmpty() {
        context.deleteDatabase(FILE)
    }

    @Test
    fun aTaskIsStillThereWhenTheDatabaseIsOpenedAgain() = runBlocking {
        val title = "Task ${UUID.randomUUID()}"
        val now = Now(Clock.System.now(), TimeZone.currentSystemDefault(), Settings().dayBoundary)
        val rules = RuleContext(now) { UUID.randomUUID().toString() }

        val settings = InMemorySettings()
        val storage = openStorage(context, settings, FILE)
        storage.tasks.run(
            Command.Add(NewTask(TaskDetails(title), now.today)),
            Settings(),
            rules
        )
        storage.close()

        val tasks = openStorage(context, settings, FILE).tasks.state.first().tasks
        assertEquals(1, tasks.count { it.title == title })
    }

    /** The file has several connections, unlike the database in memory of the other tests. */
    @Test
    fun theAlarmAndTheAppTogetherPushOnce() = runBlocking {
        val tasks = openStorage(context, InMemorySettings(), FILE).tasks
        val zone = TimeZone.UTC
        fun rules(at: Instant) =
            RuleContext(Now(at, zone, Settings().dayBoundary)) { UUID.randomUUID().toString() }

        val yesterday = rules(Clock.System.now() - 1.days)
        tasks.run(Command.OpenApp, Settings(), yesterday)
        val gym = NewTask(TaskDetails("Gym"), yesterday.now.today, Tier.MAIN)
        tasks.run(Command.Add(gym), Settings(), yesterday)

        val today = rules(Clock.System.now())
        List(8) { n ->
            val command = if (n % 2 == 0) Command.OpenApp else Command.StartDay
            async(Dispatchers.Default) { tasks.run(command, Settings(), today) }
        }.awaitAll()

        val task = tasks.state.first().tasks.single()
        assertEquals(1, task.pushCount)
        assertEquals(1, tasks.pushHistory(task.id).first().size)
    }

    private class InMemorySettings : SettingsRepository {
        override val settings = flowOf(AppSettings())

        override suspend fun read() = AppSettings()

        override suspend fun update(change: (AppSettings) -> AppSettings) = false

        override suspend fun restoreLost(change: (AppSettings) -> AppSettings) = Unit
    }

    private companion object {
        /** Not the file of the app, which is open while this runs. */
        const val FILE = "test.db"
    }
}
