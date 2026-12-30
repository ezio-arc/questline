package io.github.ezio4518.questline.core.data

import io.github.ezio4518.questline.core.sync.MergeRules
import io.github.ezio4518.questline.core.sync.SyncException
import io.github.ezio4518.questline.core.sync.SyncProblem
import io.github.ezio4518.questline.core.sync.merge
import kotlin.time.Clock
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/** How a row looks on the server and in a merge. */
internal val rowJson = Json {
    encodeDefaults = true
    ignoreUnknownKeys = true
}

/**
 * One kind of row that the sync carries.
 *
 * @property kind its name on the server, so it can never change.
 * @property firstBase stands in for the last synced version while there is none.
 * @property makesSense false for a value that is better forgotten than merged.
 * @property tidy what is left of a merged row that nobody needs any more.
 */
internal class SyncedTable<T : Any>(
    val kind: String,
    private val serializer: KSerializer<T>,
    private val rows: Rows<T>,
    private val rules: MergeRules,
    val firstBase: JsonObject? = null,
    private val makesSense: (JsonElement) -> Boolean = { true },
    private val tidy: (JsonObject) -> JsonObject = { it }
) {
    /**
     * @property save gets the new row, and the stored one that it was made from.
     * @property check throws when the app can't use a row.
     */
    class Rows<T>(
        val all: suspend () -> List<T>,
        val id: (T) -> String,
        val save: suspend (new: T, seen: T?) -> Unit,
        val check: (T) -> Unit
    )

    suspend fun bodies(): Map<String, JsonObject> = rows.all().associate {
        rows.id(it) to rowJson.encodeToJsonElement(serializer, it).jsonObject
    }

    /**
     * Merges what another phone made of a row into [mine] and saves it.
     *
     * @return what the row is now.
     */
    suspend fun save(base: JsonObject?, mine: JsonObject?, theirs: JsonObject): JsonObject {
        val sent = sensible(theirs)
        if (!canRead(sent)) throw SyncException(SyncProblem.APP_TOO_OLD, about = rowKind(kind))
        val merged = tidy(if (mine == null) sent else merge(base, sensible(mine), sent, rules))
        if (merged != mine) rows.save(read(merged), mine?.let(::read))
        return merged
    }

    /** What counts as the last synced version of [theirs], which became [saved] here. */
    fun baseOf(theirs: JsonObject, saved: JsonObject): JsonObject =
        JsonObject(theirs + (saved - sensible(theirs).keys).filterKeys { it in theirs })

    /** The merge then takes the value of the other side. */
    private fun sensible(body: JsonObject) = JsonObject(body.filterValues(makesSense))

    private fun read(body: JsonObject): T = rowJson.decodeFromJsonElement(serializer, body)

    // Every wrong value in a row ends in one of the two: a missing field, a number out of range, a
    // date that is none.
    private fun canRead(body: JsonObject): Boolean = try {
        rows.check(read(body))
        true
    } catch (_: IllegalArgumentException) {
        false
    } catch (_: IllegalStateException) {
        false
    }
}

/** Parents before children, because the server and the other phones get them in this order. */
internal fun syncedTables(
    database: QuestlineDatabase,
    settings: SettingsRepository,
    clock: Clock
): List<SyncedTable<*>> {
    val sync = database.syncDao()
    val tasks = database.taskDao()
    val days = database.dayDao()
    val inbox = database.inboxDao()
    return listOf(
        SyncedTable(
            TASK,
            TaskEntity.serializer(),
            SyncedTable.Rows(sync::tasks, { it.id }, { row, _ -> tasks.save(row) }) {
                it.toModel()
            },
            MergeRules(TASK_GROUPS, mineWins = ::isMyTaskLater)
        ),
        SyncedTable(
            CHECKLIST_ITEM,
            ChecklistItemEntity.serializer(),
            SyncedTable.Rows(sync::items, { it.id }, { row, _ -> tasks.save(row) }) {
                it.toModel()
            },
            MergeRules(mineWins = ::isMineLater)
        ),
        SyncedTable(
            PUSH_EVENT,
            PushEventEntity.serializer(),
            SyncedTable.Rows(sync::pushes, { it.id }, { row, _ -> tasks.save(row) }) {
                it.toModel()
            },
            MergeRules()
        ),
        SyncedTable(
            DAY_RECORD,
            DayRecordEntity.serializer(),
            SyncedTable.Rows(days::records, { it.date.toString() }, { row, _ -> days.save(row) }) {
                it.toModel()
            },
            MergeRules(listOf(setOf("mainTotal", MAIN_DONE)), mineWins = ::isMoreDoneHere)
        ),
        SyncedTable(
            DAY_STATE,
            DayStateEntity.serializer(),
            SyncedTable.Rows(
                all = { listOfNotNull(days.state()) },
                id = { ONLY },
                save = { row, _ -> days.save(row) },
                check = { it.toModel() }
            ),
            MergeRules(mineWins = ::isMineLaterDay),
            makesSense = { !it.isAfterTomorrow(clock.now()) }
        ),
        SyncedTable(
            INBOX_ITEM,
            InboxItemEntity.serializer(),
            SyncedTable.Rows(sync::inbox, { it.id }, { row, _ -> inbox.save(row) }) {},
            MergeRules(mineWins = ::isMineDecided),
            tidy = JsonObject::withoutTextWhenGone
        ),
        settingsTable(settings)
    )
}

/** The id of the one row that a kind has. */
internal const val ONLY = "only"

/** What a log can say about the row that couldn't be read. */
private enum class RowKind {
    TASK,
    CHECKLIST_ITEM,
    PUSH_EVENT,
    DAY_RECORD,
    DAY_STATE,
    INBOX_ITEM,
    SETTINGS
}

private fun rowKind(kind: String) = RowKind.entries.find { it.name.lowercase() == kind }
