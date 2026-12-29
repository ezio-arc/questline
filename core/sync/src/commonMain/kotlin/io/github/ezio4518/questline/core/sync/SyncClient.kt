package io.github.ezio4518.questline.core.sync

import kotlinx.serialization.json.JsonObject

/** Names one row for all phones. [kind] is the table. */
data class RowKey(val kind: String, val id: String)

/** @property body never null, because a deleted row stays, marked. */
data class SyncRow(val key: RowKey, val body: JsonObject)

/**
 * How far the pushes of a user are.
 *
 * @property count names the count that [revision] belongs to. It is another one when the server lost
 * its data and counts from the start again. Null when nobody knows it.
 */
data class Head(val revision: Long, val count: String? = null) {
    /** Whether the server doesn't have any more what somebody saw who was at [known]. */
    fun startedAgainSince(known: Head): Boolean =
        revision < known.revision || (count != null && known.count != null && count != known.count)
}

/** @property revision the newest push that is in [rows], or the one that was asked for. */
data class Pull(val rows: List<SyncRow>, val revision: Long)

/** The server, as in `docs/adr/0017-sync.md`. Every function throws a [SyncException]. */
interface SyncClient {
    /** Every row that changed after revision [after]. */
    suspend fun pull(after: Long): Pull

    /** One small answer that tells whether a pull is worth it. */
    suspend fun newest(): Head

    /**
     * Saves all of [rows], at most [MAX_ROWS], or none.
     *
     * @return the new revision. Null when the server has something newer than [known].
     */
    suspend fun push(known: Long, rows: List<SyncRow>): Long?

    companion object {
        const val MAX_ROWS = 500
    }
}

enum class SyncProblem {
    OFFLINE,

    /** The login is gone. Only the user can bring it back. */
    SIGNED_OUT,

    /** A newer version of the app wrote something that this one doesn't know. */
    APP_TOO_OLD,

    /** We turned the sync off for everybody. */
    PAUSED,
    OTHER
}

/** @property about the kind of row that the problem is about, for the log. */
class SyncException(
    val problem: SyncProblem,
    cause: Throwable? = null,
    val about: Enum<*>? = null
) : Exception("Sync failed: $problem", cause) {
    /** The HTTP status with which the server said no, for the log. */
    val status: Int? get() = (cause as? RefusedException)?.status
}
