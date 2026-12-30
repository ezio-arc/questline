package io.github.ezio4518.questline.core.testing

import io.github.ezio4518.questline.core.sync.Head
import io.github.ezio4518.questline.core.sync.Pull
import io.github.ezio4518.questline.core.sync.RowKey
import io.github.ezio4518.questline.core.sync.SyncClient
import io.github.ezio4518.questline.core.sync.SyncException
import io.github.ezio4518.questline.core.sync.SyncProblem
import io.github.ezio4518.questline.core.sync.SyncRow
import kotlinx.serialization.json.JsonObject

/** Does what `supabase/migrations` does, for one account. */
class FakeSyncServer : SyncClient {
    private class Stored(val body: JsonObject, val revision: Long)

    private val stored = linkedMapOf<RowKey, Stored>()
    var revision = 0L
        private set

    private var counts = 0

    /** A server without the newest migration doesn't say which count it is. */
    var tellsCount = true

    /** Every call fails with it. */
    var problem: SyncProblem? = null

    /** How often a device asked whether there is something new. */
    var looks = 0
        private set

    /** Runs before each answer to such a question. */
    var beforeLook: suspend () -> Unit = {}

    /** How often a device asked for the rows. */
    var pulls = 0
        private set

    /** The next push is saved, but its answer gets lost on the way. */
    var losesNextAnswer = false

    /** Runs once before the next push, as another phone that is faster. */
    var beforeNextPush: (suspend () -> Unit)? = null

    val rows: Map<RowKey, JsonObject>
        get() = stored.mapValues { it.value.body }

    fun put(key: RowKey, body: JsonObject) {
        revision++
        stored[key] = Stored(body, revision)
    }

    fun loseEverything() {
        stored.clear()
        revision = 0
        counts++
    }

    override suspend fun pull(after: Long): Pull {
        failIfAsked()
        pulls++
        val newer = stored.filterValues { it.revision > after }.entries
            .sortedBy { it.value.revision }
        return Pull(
            rows = newer.map { SyncRow(it.key, it.value.body) },
            revision = newer.lastOrNull()?.value?.revision ?: after
        )
    }

    override suspend fun newest(): Head {
        looks++
        beforeLook()
        failIfAsked()
        return Head(revision, count = "count $counts".takeIf { tellsCount })
    }

    override suspend fun push(known: Long, rows: List<SyncRow>): Long? {
        failIfAsked()
        require(rows.size in 1..SyncClient.MAX_ROWS) { "A push of ${rows.size} rows" }
        beforeNextPush?.also { beforeNextPush = null }?.invoke()
        if (known != revision) return null
        revision++
        rows.forEach { stored[it.key] = Stored(it.body, revision) }
        if (losesNextAnswer) {
            losesNextAnswer = false
            throw SyncException(SyncProblem.OFFLINE)
        }
        return revision
    }

    private fun failIfAsked() {
        problem?.let { throw SyncException(it) }
    }
}
