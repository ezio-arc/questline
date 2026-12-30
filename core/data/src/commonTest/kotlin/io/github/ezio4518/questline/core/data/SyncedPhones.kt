package io.github.ezio4518.questline.core.data

import androidx.room3.Room
import io.github.ezio4518.questline.core.model.RepeatRule
import io.github.ezio4518.questline.core.model.Settings
import io.github.ezio4518.questline.core.model.Task
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.model.Tier
import io.github.ezio4518.questline.core.rules.Command
import io.github.ezio4518.questline.core.rules.NewTask
import io.github.ezio4518.questline.core.rules.Now
import io.github.ezio4518.questline.core.rules.RuleContext
import io.github.ezio4518.questline.core.rules.TaskDetails
import io.github.ezio4518.questline.core.sync.SyncEngine
import io.github.ezio4518.questline.core.sync.SyncOutcome
import io.github.ezio4518.questline.core.testing.FakeClock
import io.github.ezio4518.questline.core.testing.FakeSyncServer
import io.github.ezio4518.questline.core.testing.InMemorySettingsRepository
import io.github.ezio4518.questline.core.testing.RecordingLogger
import kotlin.test.AfterTest
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone

/** Whole phones with the real rules and the real database, on one server. */
internal abstract class SyncedPhones {
    protected val server = FakeSyncServer()
    protected val phones = mutableListOf<Phone>()
    protected val clock = FakeClock(MORNING)
    private var ids = 0
    protected val everyDay = RepeatRule(DayOfWeek.entries.toSet())

    protected inner class Phone(
        val database: QuestlineDatabase = Room.inMemoryDatabaseBuilder<QuestlineDatabase>().open()
    ) {
        val settings = InMemorySettingsRepository()
        val logger = RecordingLogger()
        val repository = RoomTaskRepository(database)
        val inbox = RoomInboxRepository(database)
        val store = RoomSyncStore(database, settings, clock)
        val engine = SyncEngine({ server }, store, logger)

        init {
            phones += this
        }

        suspend fun send(command: Command, at: Instant = MORNING): Decision {
            clock.instant = at
            val now = Now(at, TimeZone.UTC, LocalTime(4, 0))
            return repository.run(command, Settings(), RuleContext(now) { "id${ids++}" })
        }

        suspend fun add(title: String, at: Instant = MORNING, tier: Tier = Tier.SIDE): TaskId {
            send(Command.Add(NewTask(TaskDetails(title), DAY, tier)), at)
            return tasks().first { it.title == title }.id
        }

        suspend fun edit(id: TaskId, at: Instant, change: (TaskDetails) -> TaskDetails) =
            send(Command.Edit(id, change), at)

        suspend fun tasks(): List<Task> = repository.state.first().tasks

        suspend fun task(id: TaskId): Task = tasks().first { it.id == id }

        suspend fun pushes(id: TaskId) = repository.pushHistory(id).first()

        suspend fun sync(userId: String = ME) = engine.sync(userId)

        suspend fun synced() =
            assertTrue(sync() is SyncOutcome.Done, "${logger.entries.map { it.cause }}")
    }

    @AfterTest
    fun close() = phones.forEach { it.database.close() }

    protected companion object {
        val DAY = LocalDate(2026, 12, 25)
        val MORNING = Instant.parse("2026-12-25T08:00:00Z")
        const val ME = "me"
    }
}
