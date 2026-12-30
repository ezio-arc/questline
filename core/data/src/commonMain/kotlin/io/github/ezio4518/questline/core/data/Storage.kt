package io.github.ezio4518.questline.core.data

import androidx.room3.withReadTransaction
import androidx.room3.withWriteTransaction
import io.github.ezio4518.questline.core.model.Task
import io.github.ezio4518.questline.core.rules.BY_RANK
import io.github.ezio4518.questline.core.sync.SyncStore
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Goes up when a reader of an older file would misread a new one. */
private const val EXPORT_FORMAT = 1

private const val TASK_ID = "taskId"

private val BY_DAY: Comparator<Task> =
    compareBy<Task, LocalDate?>(nullsLast()) { it.plannedDate }.thenBy { it.tier }.then(BY_RANK)

private val prettyJson = Json { prettyPrint = true }

/** The database of this phone, for the app and for the sync. */
class Storage internal constructor(
    private val database: QuestlineDatabase,
    settings: SettingsRepository,
    clock: Clock = Clock.System
) {
    val tasks: TaskRepository = RoomTaskRepository(database)
    val inbox: InboxRepository = RoomInboxRepository(database)
    val sync: SyncStore = RoomSyncStore(database, settings, clock)
    private val tables = syncedTables(database, settings, clock)

    fun close() = database.close()

    /**
     * Every task that isn't deleted, the finished ones of long ago too. Day by day in the user's own
     * order, and the Vault last.
     */
    suspend fun allTasks(): List<Task> = database.syncDao().tasks()
        .filter { it.deletedAt == null }
        .map { it.toModel() }
        .sortedWith(BY_DAY)

    /**
     * All that this app knows, as one JSON object with a list for each kind of row. What only a newer
     * app put into a row is left out.
     */
    suspend fun asJson(at: Instant): String {
        val bodies = database.withReadTransaction { tables.associate { it.kind to it.bodies() } }
        val gone = bodies.getValue(TASK).filterValues { it.isDeleted }.keys.map(::JsonPrimitive)
        val rows = bodies.mapValues { (kind, rows) ->
            // Without its task, a push or a step can't be read back.
            val isPart = kind == PUSH_EVENT || kind == CHECKLIST_ITEM
            JsonArray(rows.values.filterNot { it.isDeleted || (isPart && it[TASK_ID] in gone) })
        }
        val about = mapOf(
            "app" to JsonPrimitive("Questline"),
            "format" to JsonPrimitive(EXPORT_FORMAT),
            "exportedAt" to JsonPrimitive(at.toString())
        )
        return prettyJson.encodeToString(JsonObject(about + rows))
    }

    /**
     * How many tasks the server doesn't have as they are here. One that was only changed since the
     * last backup counts too.
     */
    suspend fun tasksNotBackedUp(): Int {
        val changed = sync.changes().mapNotNull { row ->
            when (row.key.kind) {
                TASK -> row.key.id
                CHECKLIST_ITEM, PUSH_EVENT -> (row.body[TASK_ID] as? JsonPrimitive)?.content
                else -> null
            }
        }.toSet()
        return allTasks().count { it.id.value in changed }
    }

    /**
     * Removes every task and every item of the inbox from this phone. The settings stay.
     *
     * @param evenIfOnlyHere the user knows that some of it is on no server, and wants it gone.
     * @return false when the server doesn't have all of it yet. Then nothing was removed.
     */
    suspend fun erase(evenIfOnlyHere: Boolean = false): Boolean = database.withWriteTransaction {
        val isSafe = sync.changes().none { it.key.kind != SETTINGS }
        if (!isSafe && !evenIfOnlyHere) return@withWriteTransaction false
        database.syncDao().deleteBases()
        with(database.eraseDao()) {
            // Children first, because of the foreign keys.
            eraseItems()
            erasePushes()
            eraseTasks()
            eraseInbox()
            eraseRecords()
            eraseDay()
            eraseState()
        }
        true
    }
}
