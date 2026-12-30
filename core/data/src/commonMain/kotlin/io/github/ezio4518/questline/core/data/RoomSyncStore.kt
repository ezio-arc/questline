package io.github.ezio4518.questline.core.data

import androidx.room3.withReadTransaction
import androidx.room3.withWriteTransaction
import io.github.ezio4518.questline.core.sync.Head
import io.github.ezio4518.questline.core.sync.Pull
import io.github.ezio4518.questline.core.sync.RowKey
import io.github.ezio4518.questline.core.sync.SyncRow
import io.github.ezio4518.questline.core.sync.SyncStore
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/** [SyncStore] on the phone's own database. */
internal class RoomSyncStore(
    private val database: QuestlineDatabase,
    private val settings: SettingsRepository,
    clock: Clock = Clock.System
) : SyncStore {
    private val dao = database.syncDao()
    private val tables = syncedTables(database, settings, clock)
    private val repair = Repair(database)

    /** Whether the rows that an older version of the app kept have been looked at. */
    private var hasAdopted = false

    override suspend fun begin(userId: String): Head = database.withWriteTransaction {
        if (!hasAdopted) adopt()
        hasAdopted = true
        if (dao.state()?.userId != userId) start(userId)
        head(userId)
    }

    override suspend fun head(userId: String): Head =
        dao.state()?.takeIf { it.userId == userId }?.let { Head(it.revision, it.count) } ?: Head(0)

    /** Every row that was synced has one here, unless its kind was unknown to the app at that time. */
    private suspend fun adopt() {
        val bases = dao.bases().groupBy { it.kind }
        val synced = bases[SETTINGS]?.singleOrNull()?.toJson()
        settings.restoreLost { now -> synced?.let(now::onTopOf) ?: now }
        for (table in tables) {
            val kept = bases[table.kind] ?: continue
            val known = table.bodies().keys
            for (base in kept.filter { it.id !in known }) {
                table.save(base = null, mine = null, theirs = base.toJson())
            }
        }
    }

    override suspend fun counts(count: String) = save { it.copy(count = count) }

    override suspend fun forgetServer() = database.withWriteTransaction {
        dao.state()?.let { start(it.userId) } ?: Unit
    }

    private suspend fun start(userId: String) {
        dao.deleteBases()
        dao.save(SyncStateEntity(userId, revision = 0))
    }

    /** The settings are saved last. They are in a file, which a failed transaction can't take back. */
    override suspend fun apply(pull: Pull) = database.withWriteTransaction {
        val pulled = pull.rows.groupBy { it.key.kind }
        val bases = dao.basesByKey()
        val takesTheirDay = bases.isEmpty() && isNewPhone(database)
        val stopped = mutableMapOf<String, Instant>()
        for (table in tables) {
            val mine = if (table.kind in pulled) table.bodies() else emptyMap()
            for (row in pulled[table.kind].orEmpty()) {
                val own = mine[row.key.id]
                // With itself as the base, the own day has no change that could win.
                val isTheirDay = takesTheirDay && table.kind == DAY_STATE
                val base = if (isTheirDay) own else bases[row.key] ?: table.firstBase
                val saved = table.save(base, own?.over(base), row.body)
                if (table.kind == TASK) {
                    if (saved.isMovedBy(row.body, base)) dao.deleteOwnRollovers(row.key.id)
                    endOfSeries(base, own, row.body)?.let { stopped[row.key.id] = it }
                }
                saveBase(row.key, table.baseOf(row.body, saved))
            }
        }
        repair.run(stopped)
        // A newer app has more kinds. They wait here for the update of this one.
        val unknown = pulled - tables.map { it.kind }.toSet()
        unknown.values.flatten().forEach { saveBase(it.key, it.body) }
        save { it.copy(revision = pull.revision) }
    }

    override suspend fun changes(): List<SyncRow> = database.withReadTransaction {
        val bases = dao.basesByKey()
        tables.flatMap { table ->
            table.bodies().mapNotNull { (id, own) ->
                val key = RowKey(table.kind, id)
                val base = bases[key]
                SyncRow(key, own.over(base)).takeIf { it.body != base }
            }
        }
    }

    override suspend fun pushed(rows: List<SyncRow>, revision: Long) =
        database.withWriteTransaction {
            rows.forEach { saveBase(it.key, it.body) }
            save { it.copy(revision = revision) }
        }

    private suspend fun saveBase(key: RowKey, body: JsonObject) =
        dao.save(SyncBaseEntity(key.kind, key.id, body.toString()))

    private suspend fun save(change: (SyncStateEntity) -> SyncStateEntity) =
        dao.save(change(checkNotNull(dao.state()) { "begin comes first" }))
}

private suspend fun SyncDao.basesByKey(): Map<RowKey, JsonObject> =
    bases().associate { RowKey(it.kind, it.id) to it.toJson() }

private fun SyncBaseEntity.toJson() = Json.parseToJsonElement(body).jsonObject

/**
 * It opened its first day today, so the days since the last one of the backup would stay without a
 * record. An older task tells that the phone is not new.
 */
private suspend fun isNewPhone(database: QuestlineDatabase): Boolean {
    val firstDay = database.dayDao().state()?.lastRolloverDate ?: return true
    val since = firstDay.atStartOfDayIn(TimeZone.UTC) - 1.days
    return database.dayDao().records().isEmpty() &&
        database.syncDao().tasks().none { it.createdAt < since }
}
