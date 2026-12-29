package io.github.ezio4518.questline.core.data

import io.github.ezio4518.questline.core.connect.ConnectException
import io.github.ezio4518.questline.core.connect.ConnectProblem
import io.github.ezio4518.questline.core.connect.Connection
import io.github.ezio4518.questline.core.connect.Connector
import io.github.ezio4518.questline.core.connect.Outcome
import io.github.ezio4518.questline.core.rules.Command
import kotlin.time.Clock
import kotlinx.coroutines.flow.first

/** Brings the inbox and its tasks in line with one service. */
internal class InboxReader(
    private val inbox: InboxRepository,
    private val quests: Quests,
    private val clock: Clock
) {
    /**
     * Asks for the list, and then for each item that isn't in it any more. A service can refuse one
     * item for good, so that alone doesn't keep the others from being looked at.
     *
     * @return the problems of single items.
     * @throws ConnectException when the service says nothing at all.
     */
    suspend fun look(connector: Connector, connection: Connection): Set<ConnectProblem> {
        useNewNames(connector, connection)
        val open = connector.openItems(connection)
        inbox.found(open, clock.now())
        val ids = open.map { it.id }.toSet()
        return inbox.followed(connection.source, connection.account)
            .filter { it.item.id !in ids }
            .mapNotNull { problemOf { settle(it, connector, connection) } }
            .toSet()
    }

    /**
     * What still waits for [old] goes, unless [new] is the same user. Another device that is still
     * connected brings it back with its next look.
     */
    suspend fun leave(old: Connection, connector: Connector, new: Connection? = null) {
        val was = try {
            connector.renewed(old)
        } catch (_: ConnectException) {
            old
        }
        useNewNames(connector, was)
        val stays = new?.let { setOf(it.account, connector.oldNames(it)?.account) }.orEmpty()
        if (was.account !in stays) removeWaiting(was)
    }

    private suspend fun removeWaiting(connection: Connection) = inbox.left(
        inbox.waiting.first()
            .filter { it.source == connection.source && it.account == connection.account }
            .map { it.id },
        clock.now()
    )

    private suspend fun useNewNames(connector: Connector, connection: Connection) {
        val old = connector.oldNames(connection) ?: return
        inbox.renamed(connection.source, old, connection.account, clock.now())
    }

    private suspend fun problemOf(settle: suspend () -> Unit): ConnectProblem? = try {
        settle()
        null
    } catch (e: ConnectException) {
        if (e.problem.endsLook) throw e
        e.problem
    }

    private suspend fun settle(
        followed: FollowedItem,
        connector: Connector,
        connection: Connection
    ) {
        val isOver = when (val outcome = connector.outcomeOf(followed.item, connection)) {
            // Without the tick, the item stays and the next look tries again.
            is Outcome.Done -> followed.taskId?.let {
                val finished = Command.FinishedOutside(it, outcome.at)
                quests.send(finished, Surface.SYNC) is CommandResult.Saved
            } ?: true

            Outcome.NotMine -> true
            Outcome.StillOpen, Outcome.Unknown -> false
        }
        if (isOver) inbox.left(listOf(followed.item.id), clock.now())
    }
}
