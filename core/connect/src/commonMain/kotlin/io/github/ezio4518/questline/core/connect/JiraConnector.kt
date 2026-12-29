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

private const val ID_PREFIX = "jira:"

/** Jira refuses each of the two kinds of token in one of these ways at the address of the other. */
private val WRONG_ADDRESS = setOf(ConnectProblem.WRONG_TOKEN, ConnectProblem.MOVED)

private const val WHAT_BECAME_OF_IT =
    "status,assignee,project,statuscategorychangedate,resolutiondate"

private val SITE = Regex("[a-z0-9][a-z0-9-]{0,62}")
private val CLOUD_ID = Regex("[A-Za-z0-9-]+")
private val NUMBER = Regex("[0-9]+")
private val OFFSET_WITHOUT_COLON = Regex("([+-][0-9]{2})([0-9]{2})$")

/** Jira Cloud. A server that a company runs itself has another login. */
class JiraConnector(private val web: Web) : Connector {
    override val source = InboxSource.JIRA

    override suspend fun connect(login: Login): Connection {
        val site = siteOf(login.site) ?: throw ConnectException(ConnectProblem.WRONG_SITE)
        val typed = login.cleaned().copy(site = site, email = login.email.trim())
        val connection = accepted(typed, web.cloudIdOf(site))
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
        val fields = item.id.value.substringAfterLast('/').takeIf(NUMBER::matches)?.let { id ->
            web.find(
                Issue.serializer(),
                "${connection.address}/issue/$id",
                connection.headers,
                // Without failFast, Jira leaves out what it couldn't load, as if nobody had the issue.
                mapOf("fields" to WHAT_BECAME_OF_IT, "failFast" to "true")
            )
        }?.fields
        return when {
            fields?.status == null -> Outcome.Unknown
            fields.status.statusCategory.key == DONE ->
                Outcome.Done(
                    (fields.statuscategorychangedate ?: fields.resolutiondate)?.toInstant()
                )

            fields.assignee?.accountId != connection.person -> Outcome.NotMine
            isArchived(fields.project, connection) -> Outcome.NotMine
            else -> Outcome.StillOpen
        }
    }

    /** The search leaves such a project out, but its issues can still be read one by one. */
    private suspend fun isArchived(project: Project?, connection: Connection): Boolean =
        project?.id?.takeIf(NUMBER::matches)?.let { id ->
            web.find(Project.serializer(), "${connection.address}/project/$id", connection.headers)
        }?.archived == true

    override suspend fun renewed(connection: Connection): Connection {
        if (connection.place != connection.login.site) return connection
        val cloudId = connection.cloudId ?: web.cloudIdOf(connection.login.site)
        return connection.copy(account = accountAt(cloudId ?: connection.place, connection.person))
    }

    override fun oldNames(connection: Connection): OldNames? {
        val (place, site) = connection.place to connection.login.site
        if (place == site) return null
        return OldNames(accountAt(site, connection.person)) { old ->
            idAt(place, old.value.substringAfterLast('/'))
        }
    }

    /** Tries the address of the site, and then the one for tokens with scopes. */
    private suspend fun accepted(login: Login, cloudId: String?): Connection {
        val place = cloudId ?: login.site
        val refusal = try {
            return checked(Connection(source, login, place, name = ""))
        } catch (e: ConnectException) {
            if (cloudId == null || e.problem !in WRONG_ADDRESS) throw e
            e
        }
        return try {
            checked(Connection(source, login, place, name = "", cloudId))
        } catch (e: ConnectException) {
            throw if (e.problem == ConnectProblem.WRONG_TOKEN) refusal else e
        }
    }

    private suspend fun checked(tried: Connection): Connection {
        val user = myself(tried)
        return tried.copy(
            account = accountAt(tried.account, user.accountId),
            name = user.displayName ?: tried.login.email
        )
    }

    /** A site can be there without Jira, for example with Confluence alone. */
    private suspend fun myself(connection: Connection): User =
        web.find(User.serializer(), "${connection.address}/$MYSELF", connection.headers)
            ?: throw ConnectException(ConnectProblem.WRONG_SITE)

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
        id = idAt(connection.place, id),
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
        val assignee: User? = null,
        val project: Project? = null,
        val statuscategorychangedate: String? = null,
        val resolutiondate: String? = null
    )

    @Serializable
    private class Project(val id: String, val archived: Boolean = false)

    @Serializable
    private class Status(val name: String, val statusCategory: Category)

    @Serializable
    private class Category(val key: String)

    @Serializable
    private class Named(val name: String)
}

@Serializable
private class Tenant(val cloudId: String)

/** @return null when the site doesn't tell. Then its name has to do, until it does. */
private suspend fun Web.cloudIdOf(site: String): String? = try {
    find(Tenant.serializer(), "https://$site$CLOUD/_edge/tenant_info")
        ?.cloudId?.takeIf(CLOUD_ID::matches)
} catch (e: ConnectException) {
    if (e.problem.endsLook) throw e
    null
}

/**
 * One person has the same id on every site, but the issues of two sites are not the same.
 *
 * @param place the cloud id of the site, because a site can get another name. An older app used the
 * name.
 */
private fun accountAt(place: String, person: String) = "$place/$person"

private fun idAt(place: String, issue: String) = InboxItemId("$ID_PREFIX$place/$issue")

private val Connection.place: String get() = account.substringBefore('/')
private val Connection.person: String get() = account.substringAfter('/')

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
