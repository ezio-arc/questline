package io.github.ezio4518.questline.core.connect

import io.github.ezio4518.questline.core.model.InboxItem
import io.github.ezio4518.questline.core.model.InboxItemId
import io.github.ezio4518.questline.core.model.InboxSource
import io.ktor.http.HttpHeaders
import kotlin.time.Instant
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer

private const val API = "https://api.github.com"
private const val OPEN = "is:pr is:open archived:false"
private const val ASKED_FOR_REVIEW = "$OPEN user-review-requested:@me"
private const val WRITTEN_BY_USER = "$OPEN author:@me"

private const val CLOSED = "closed"

/** A review that the user has begun and not sent. */
private const val PENDING = "PENDING"

private val PULL = Regex("([A-Za-z0-9-]+)/([A-Za-z0-9._-]+)#([0-9]+)")

class GitHubConnector(private val web: Web) : Connector {
    override val source = InboxSource.GITHUB

    override suspend fun connect(login: Login): Connection {
        val typed = login.cleaned()
        val user = web.get(User.serializer(), "$API/user", typed.headers)
        val connection = Connection(source, typed, user.id.toString(), user.login)
        // Shows now, and not at the first look, when the token may not search.
        page(connection, ASKED_FOR_REVIEW, number = 1, size = 1)
        return connection
    }

    override suspend fun openItems(connection: Connection): List<InboxItem> =
        search(connection, ASKED_FOR_REVIEW, REVIEW) + search(connection, WRITTEN_BY_USER, OWN)

    private suspend fun search(
        connection: Connection,
        query: String,
        tag: String
    ): List<InboxItem> {
        val items = mutableListOf<InboxItem>()
        for (number in 1..MAX_PAGES) {
            val found = page(connection, query, number, PAGE_SIZE).items
            items += found.map { it.toItem(connection, tag) }
            if (found.size < PAGE_SIZE) break
        }
        return items
    }

    override suspend fun outcomeOf(item: InboxItem, connection: Connection): Outcome {
        val address = addressOf(item) ?: return Outcome.UNKNOWN
        val headers = connection.login.headers
        val pull = web.find(Pull.serializer(), address, headers)
        fun User?.isMe() = this?.id?.toString() == connection.account
        return when {
            pull == null -> Outcome.UNKNOWN
            pull.state == CLOSED -> Outcome.DONE
            pull.user.isMe() || pull.reviewers.any { it.isMe() } -> Outcome.STILL_OPEN
            web.get(Review.list, "$address/reviews", headers, allOnOnePage)
                .any { it.user.isMe() && it.state != PENDING } -> Outcome.DONE

            else -> Outcome.NOT_MINE
        }
    }

    private fun addressOf(item: InboxItem): String? = PULL.matchEntire(item.key)?.destructured
        ?.let { (owner, repo, number) ->
            // Two dots would lead to another address.
            "$API/repos/$owner/$repo/pulls/$number".takeIf { repo.any { it != '.' } }
        }

    private suspend fun page(connection: Connection, query: String, number: Int, size: Int) =
        web.get(
            Page.serializer(),
            "$API/search/issues",
            connection.login.headers,
            mapOf(
                "q" to query,
                "sort" to "updated",
                "per_page" to size.toString(),
                "page" to number.toString()
            )
        )

    private fun Found.toItem(connection: Connection, tag: String): InboxItem {
        val repository = repositoryUrl.substringAfter("/repos/")
        return InboxItem(
            // Two people can be asked to review the same one, and each has to do it.
            id = InboxItemId("github:${connection.account}/$id"),
            source = source,
            account = connection.account,
            key = "$repository#$number",
            title = title,
            url = "https://github.com/$repository/pull/$number",
            tags = listOf(repository.substringAfter('/'), tag),
            createdAt = createdAt
        )
    }

    @Serializable
    private class User(val id: Long, val login: String)

    @Serializable
    private class Page(val items: List<Found>)

    @Serializable
    private class Found(
        val id: Long,
        val number: Int,
        val title: String,
        @SerialName("repository_url") val repositoryUrl: String,
        @SerialName("created_at") val createdAt: Instant
    )

    @Serializable
    private class Pull(
        val state: String,
        val user: User? = null,
        @SerialName("requested_reviewers") val reviewers: List<User> = emptyList()
    )

    @Serializable
    private class Review(val state: String, val user: User? = null) {
        companion object {
            val list = ListSerializer(serializer())
        }
    }

    companion object {
        const val REVIEW = "Review"
        const val OWN = "My PR"
        private val allOnOnePage = mapOf("per_page" to PAGE_SIZE.toString())
    }
}

private val Login.headers: Map<String, String>
    get() = mapOf(
        HttpHeaders.Authorization to "Bearer ${token.value}",
        HttpHeaders.Accept to "application/vnd.github+json",
        "X-GitHub-Api-Version" to "2022-11-28"
    )
