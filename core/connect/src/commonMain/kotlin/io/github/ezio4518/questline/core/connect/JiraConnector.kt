package io.github.ezio4518.questline.core.connect

import io.github.ezio4518.questline.core.model.InboxItem
import io.github.ezio4518.questline.core.model.InboxItemId
import io.github.ezio4518.questline.core.model.InboxSource
import io.ktor.http.HttpHeaders
import kotlin.io.encoding.Base64
import kotlin.time.Instant
import kotlinx.serialization.Serializable

private const val CLOUD = ".atlassian.net"
private const val MYSELF = "myself"
private const val OPEN_AND_MINE =
    "assignee = currentUser() AND statusCategory != Done ORDER BY updated DESC"

/** Jira's own name for every status that means the end, whatever the team calls it. */
private const val DONE = "done"

private val SITE = Regex("[a-z0-9][a-z0-9-]{0,62}")
private val CLOUD_ID = Regex("[A-Za-z0-9-]+")
private val ISSUE_ID = Regex("[0-9]+")
private val OFFSET_WITHOUT_COLON = Regex("([+-][0-9]{2})([0-9]{2})$")

/** Jira Cloud. A server that a company runs itself has another login. */
class JiraConnector(private val web: Web) : Connector {
    override val source = InboxSource.JIRA

    override suspend fun connect(login: Login): Connection {
        val site = siteOf(login.site) ?: throw ConnectException(ConnectProblem.WRONG_SITE)
        val typed = login.cleaned().copy(site = site, email = login.email.trim())
        val cloudId = cloudIdOf(site)
        val connection = accepted(typed, cloudId = null) ?: accepted(typed, cloudId)
            ?: throw ConnectException(ConnectProblem.WRONG_TOKEN)
        // Shows now, and not at the first look, when the token may not read issues.
        page(connection, size = 1, next = null)
        return connection
    }

    override suspend fun openItems(connection: Connection): List<InboxItem> {
        // Jira answers a search with an expired token as if there were no issues.
        myself(connection)
        val items = mutableListOf<InboxItem>()
        var next: String? = null
        repeat(MAX_PAGES) {
            val page = page(connection, PAGE_SIZE, next)
            items += page.issues.map { it.toItem(connection) }
            next = page.nextPageToken ?: return items
        }
        return items
    }

    override suspend fun outcomeOf(item: InboxItem, connection: Connection): Outcome {
        val fields = item.id.value.substringAfterLast('/').takeIf(ISSUE_ID::matches)?.let { id ->
            web.find(
                Issue.serializer(),
                "${connection.address}/issue/$id",
                connection.headers,
                mapOf("fields" to "status,assignee")
            )
        }?.fields
        return when {
            fields?.status == null -> Outcome.UNKNOWN
            fields.status.statusCategory.key == DONE -> Outcome.DONE
            fields.assignee?.let { connection.login.accountOf(it) } == connection.account ->
                Outcome.STILL_OPEN

            else -> Outcome.NOT_MINE
        }
    }

    private suspend fun cloudIdOf(site: String): String =
        web.find(Tenant.serializer(), "https://$site$CLOUD/_edge/tenant_info")
            ?.cloudId?.takeIf(CLOUD_ID::matches)
            ?: throw ConnectException(ConnectProblem.WRONG_SITE)

    /** @return null when the token doesn't fit this address. The other kind of token may. */
    private suspend fun accepted(login: Login, cloudId: String?): Connection? {
        val tried = Connection(source, login, account = "", name = "", cloudId)
        return try {
            val user = myself(tried)
            tried.copy(account = login.accountOf(user), name = user.displayName ?: login.email)
        } catch (e: ConnectException) {
            if (e.problem == ConnectProblem.WRONG_TOKEN) null else throw e
        }
    }

    private suspend fun myself(connection: Connection) =
        web.get(User.serializer(), "${connection.address}/$MYSELF", connection.headers)

    private suspend fun page(connection: Connection, size: Int, next: String?) = web.get(
        Page.serializer(),
        "${connection.address}/search/jql",
        connection.headers,
        buildMap {
            put("jql", OPEN_AND_MINE)
            put("fields", "summary,status,issuetype,priority,created")
            put("maxResults", size.toString())
            next?.let { put("nextPageToken", it) }
        }
    )

    private fun Issue.toItem(connection: Connection) = InboxItem(
        id = InboxItemId("jira:${connection.login.site}/$id"),
        source = source,
        account = connection.account,
        key = key,
        title = fields.summary ?: key,
        url = "https://${connection.login.site}$CLOUD/browse/$key",
        tags = listOfNotNull(
            fields.issuetype?.name,
            fields.status?.name,
            fields.priority?.name
        ),
        createdAt = fields.created?.toInstant() ?: Instant.fromEpochSeconds(0)
    )

    @Serializable
    private class Tenant(val cloudId: String)

    @Serializable
    private class User(val accountId: String, val displayName: String? = null)

    @Serializable
    private class Page(val issues: List<Issue> = emptyList(), val nextPageToken: String? = null)

    @Serializable
    private class Issue(val id: String, val key: String, val fields: Fields)

    @Serializable
    private class Fields(
        val summary: String? = null,
        val status: Status? = null,
        val issuetype: Named? = null,
        val priority: Named? = null,
        val created: String? = null,
        val assignee: User? = null
    )

    @Serializable
    private class Status(val name: String, val statusCategory: Category)

    @Serializable
    private class Category(val key: String)

    @Serializable
    private class Named(val name: String)

    /** One person has the same id on every site, but the issues of two sites are not the same. */
    private fun Login.accountOf(user: User) = "$site/${user.accountId}"
}

/** A token with scopes works only at the address of Atlassian, and one without only at the site. */
private val Connection.address: String
    get() = when (cloudId) {
        null -> "https://${login.site}$CLOUD/rest/api/3"
        else -> "https://api.atlassian.com/ex/jira/$cloudId/rest/api/3"
    }

private val Connection.headers: Map<String, String>
    get() {
        val both = "${login.email}:${login.token.value}"
        return mapOf(
            HttpHeaders.Authorization to "Basic ${Base64.encode(both.encodeToByteArray())}"
        )
    }

/**
 * `acme` for each of `acme`, `acme.atlassian.net` and a whole address from the browser. Null for any
 * other host, because the token goes there.
 */
internal fun siteOf(typed: String): String? = typed.trim().lowercase()
    .substringAfter("://").substringBefore('/').removeSuffix(CLOUD)
    .takeIf(SITE::matches)

/** Jira writes `+0530`, which isn't an instant for Kotlin. */
private fun String.toInstant(): Instant? =
    Instant.parseOrNull(replace(OFFSET_WITHOUT_COLON, "$1:$2"))
