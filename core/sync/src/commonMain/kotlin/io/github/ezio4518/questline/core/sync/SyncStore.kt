package io.github.ezio4518.questline.core.sync

/** The phone's side of the sync. Each function is one transaction. */
interface SyncStore {
    /**
     * Gets ready to sync with the account [userId].
     *
     * @return how far this phone is. An account that is new here starts at 0.
     */
    suspend fun begin(userId: String): Head

    /** How far this phone is with the account [userId], without a change to anything. */
    suspend fun head(userId: String): Head

    /**
     * Merges what other phones changed into the own rows.
     *
     * @throws SyncException with [SyncProblem.APP_TOO_OLD], and then nothing was changed.
     */
    suspend fun apply(pull: Pull)

    /** What the server doesn't have yet. A row comes after the rows that it needs. */
    suspend fun changes(): List<SyncRow>

    /** The server has [rows] now. A change that the user made in the meantime stays a change. */
    suspend fun pushed(rows: List<SyncRow>, revision: Long)

    /** Remembers which [count] of the server the revisions belong to. */
    suspend fun counts(count: String)

    /** The server lost its data, so everything on this phone is a change again. */
    suspend fun forgetServer()
}
