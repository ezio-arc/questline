package io.github.ezio4518.questline.core.testing

import io.github.ezio4518.questline.core.connect.ConnectException
import io.github.ezio4518.questline.core.connect.ConnectProblem
import io.github.ezio4518.questline.core.connect.Connection
import io.github.ezio4518.questline.core.connect.ConnectionStore
import io.github.ezio4518.questline.core.connect.Connector
import io.github.ezio4518.questline.core.connect.Login
import io.github.ezio4518.questline.core.connect.Outcome
import io.github.ezio4518.questline.core.model.InboxItem
import io.github.ezio4518.questline.core.model.InboxItemId
import io.github.ezio4518.questline.core.model.InboxSource
import kotlin.time.Instant

class InMemoryConnectionStore(var saved: List<Connection> = emptyList()) : ConnectionStore {
    var isBroken = false

    override suspend fun read(): List<Connection> = saved

    override suspend fun write(connections: List<Connection>): Boolean {
        if (!isBroken) saved = connections
        return !isBroken
    }
}

/** A service whose list and answers a test sets by hand. */
class FakeConnector(override val source: InboxSource = InboxSource.JIRA) : Connector {
    var problem: ConnectProblem? = null
    var open: List<InboxItem> = emptyList()

    /** For items that aren't in [open]. */
    var outcome = Outcome.UNKNOWN

    /** How often somebody asked for the list. */
    var looks = 0
        private set

    override suspend fun connect(login: Login): Connection {
        failIfAsked()
        return Connection(source, login, account = login.token.value, name = "Asha")
    }

    override suspend fun openItems(connection: Connection): List<InboxItem> {
        looks++
        failIfAsked()
        return open
    }

    override suspend fun outcomeOf(item: InboxItem, connection: Connection): Outcome {
        failIfAsked()
        return outcome
    }

    private fun failIfAsked() {
        problem?.let { throw ConnectException(it) }
    }
}

/** [account] is the token that [FakeConnector] was connected with. */
fun exampleItem(
    number: Int,
    title: String = "Item $number",
    source: InboxSource = InboxSource.JIRA,
    account: String = "me",
    tags: List<String> = listOf("Bug", "To Do", "High")
) = InboxItem(
    id = InboxItemId("${source.name.lowercase()}:$number"),
    source = source,
    account = account,
    key = "PLAT-$number",
    title = title,
    url = "https://example.com/$number",
    tags = tags,
    createdAt = Instant.fromEpochSeconds(number.toLong())
)
