package io.github.ezio4518.questline.core.sync

import io.github.ezio4518.questline.core.logging.Logger
import io.github.ezio4518.questline.core.logging.error
import io.github.ezio4518.questline.core.logging.warn
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** @property received how many rows came in. After a lost answer these can be the own ones. */
sealed interface SyncOutcome {
    val received: Int

    data class Done(override val received: Int, val sent: Int) : SyncOutcome

    data class Failed(val problem: SyncProblem, override val received: Int = 0) : SyncOutcome
}

/** What a short question to the server found out. */
sealed interface ServerLook {
    /** The server has something that this device doesn't. */
    data object HasNews : ServerLook

    data object HasNoNews : ServerLook

    data class Failed(val problem: SyncProblem) : ServerLook
}

/**
 * Pull, merge, push, and again from the start when another phone was faster.
 *
 * @param clientOf the server for one user, so that a sync never goes on in the account of another.
 */
class SyncEngine(
    private val clientOf: (userId: String) -> SyncClient,
    private val store: SyncStore,
    private val logger: Logger
) {
    private val oneAtATime = Mutex()

    suspend fun sync(userId: String): SyncOutcome = oneAtATime.withLock {
        val run = SyncRun(clientOf(userId), store, logger)
        val problem = problemOf { run.sync(userId) }
        if (problem == null) {
            SyncOutcome.Done(run.received, run.sent)
        } else {
            SyncOutcome.Failed(problem, run.received)
        }
    }

    // The database has no common exception type for all the ways in which saving can fail.
    @Suppress("TooGenericExceptionCaught")
    private suspend fun problemOf(sync: suspend () -> Unit): SyncProblem? = try {
        sync()
        null
    } catch (e: CancellationException) {
        throw e
    } catch (e: SyncException) {
        if (e.problem !in EXPECTED) {
            logger.error(SyncEvent.SYNC_FAILED, e) {
                put(SyncField.PROBLEM, e.problem)
                e.about?.let { put(SyncField.ABOUT, it) }
            }
        }
        e.problem
    } catch (e: Exception) {
        logger.error(SyncEvent.SYNC_FAILED, e) { put(SyncField.PROBLEM, SyncProblem.OTHER) }
        SyncProblem.OTHER
    }

    /**
     * Asks for news every few seconds, so it leaves the report of a problem to the next real sync,
     * and never makes one wait for its answer.
     */
    @Suppress("TooGenericExceptionCaught")
    suspend fun look(userId: String): ServerLook = try {
        val server = clientOf(userId).newest()
        val known = store.head(userId)
        val isBehind = server.revision != known.revision || server.startedAgainSince(known)
        if (isBehind) ServerLook.HasNews else ServerLook.HasNoNews
    } catch (e: CancellationException) {
        throw e
    } catch (e: SyncException) {
        ServerLook.Failed(e.problem)
    } catch (_: Exception) {
        ServerLook.Failed(SyncProblem.OTHER)
    }

    private companion object {
        /** The user sees them, and nobody can repair them in the code. */
        val EXPECTED = setOf(SyncProblem.OFFLINE, SyncProblem.SIGNED_OUT)
    }
}

/** One sync from its start to its end, with what it did so far. */
private class SyncRun(
    private val client: SyncClient,
    private val store: SyncStore,
    private val logger: Logger
) {
    private var known = 0L
    var received = 0
        private set
    var sent = 0
        private set

    suspend fun sync(userId: String) {
        start(store.begin(userId))
        repeat(MAX_TRIES) {
            pull()
            if (push(store.changes())) return
        }
        throw SyncException(SyncProblem.OTHER)
    }

    private suspend fun start(phone: Head) {
        known = phone.revision
        val server = client.newest()
        if (server.startedAgainSince(phone)) {
            logger.warn(SyncEvent.SERVER_STARTED_AGAIN)
            store.forgetServer()
            known = 0
        }
        server.count?.takeIf { it != phone.count }?.let { store.counts(it) }
    }

    private suspend fun pull() {
        val pull = client.pull(known)
        if (pull.rows.isEmpty()) return
        store.apply(pull)
        known = pull.revision
        received += pull.rows.size
    }

    /** @return false when another phone was faster. */
    private suspend fun push(changes: List<SyncRow>): Boolean {
        for (rows in changes.chunked(SyncClient.MAX_ROWS)) {
            val revision = client.push(known, rows) ?: return false
            store.pushed(rows, revision)
            known = revision
            sent += rows.size
        }
        return true
    }

    private companion object {
        const val MAX_TRIES = 5
    }
}
