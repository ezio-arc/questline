package io.github.ezio4518.questline.core.connect

import io.github.ezio4518.questline.core.model.InboxItem
import io.github.ezio4518.questline.core.model.InboxItemId
import io.github.ezio4518.questline.core.model.InboxSource
import io.github.ezio4518.questline.core.words.InboxTexts
import io.ktor.http.HttpHeaders
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer

private const val API = "https://api.github.com"
private const val OPEN = "is:pr is:open draft:false archived:false"
private const val ASKED_FOR_REVIEW = "$OPEN user-review-requested:@me"
private const val WRITTEN_BY_USER = "$OPEN author:@me"

private const val CLOSED = "closed"

/** A review that the user has begun and not sent. */
private const val PENDING = "PENDING"

/** This device noted when it saw the request, and GitHub when the review came. */
private val CLOCKS_DIFFER_BY = 5.minutes

/** The accounts that a company manages have an underscore. */
private val PULL = Regex("([A-Za-z0-9_-]+)/([A-Za-z0-9._-]+)#([0-9]+)")

/** Only github.com. A server that a company runs itself has another address. */
class GitHubConnector(private val web: Web, private val clock: Clock = Clock.System) : Connector {
    override val source = InboxSource.GITHUB

    override suspend fun connect(login: Login): Connection {
        val typed = login.cleaned()
        val user = web.get(User.serializer(), "$API/user", typed.headers)
        val connection = Connection(source, typed, user.id.toString(), user.login)
        // Shows now, and not at the first look, when the token may not search.
        page(connection, ASKED_FOR_REVIEW, number = 1, size = 1)
        return connection
    }

    override suspend fun openItems(connection: Connection): List<InboxItem> {
        // GitHub doesn't say when it asked for a review, and an old one can be asked for today.
        val now = clock.now()
        return search(connection, ASKED_FOR_REVIEW)
            .map { it.toItem(connection, InboxTexts.REVIEW, createdAt = now) } +
            search(connection, WRITTEN_BY_USER)
                .map { it.toItem(connection, InboxTexts.OWN_PULL_REQUEST, it.createdAt) }
    }

    private suspend fun search(connection: Connection, query: String): List<Found> {
        val all = mutableListOf<Found>()
        for (number in 1..MAX_PAGES) {
            val found = page(connection, query, number, PAGE_SIZE).items
            all += found
            if (found.size < PAGE_SIZE) break
        }
        return all
    }

    override suspend fun outcomeOf(item: InboxItem, connection: Connection): Outcome {
        val address = addressOf(item) ?: return Outcome.Unknown
        val pull = web.find(Pull.serializer(), address, connection.login.headers)
        return when {
            pull == null -> Outcome.Unknown
            pull.state == CLOSED -> Outcome.Done(pull.closedAt)
            pull.base?.repo?.archived == true -> Outcome.NotMine
            pull.user.isMe(connection) || pull.reviewers.any { it.isMe(connection) } ->
                if (pull.draft) Outcome.NotMine else Outcome.StillOpen

            else -> outcomeOfReview(item, address, connection)
        }
    }

    /** A review from before the user was asked, for this [item], is about an earlier request. */
    private suspend fun outcomeOfReview(
        item: InboxItem,
        address: String,
        connection: Connection
    ): Outcome {
        val askedAt = item.createdAt - CLOCKS_DIFFER_BY
        var number = 0
        var isLast: Boolean
        var mine: Review?
        do {
            number++
            val reviews = web.get(
                Review.list,
                "$address/reviews",
                connection.login.headers,
                pageOf(PAGE_SIZE, number)
            )
            isLast = reviews.size < PAGE_SIZE
            mine = reviews.find { it.isSentBy(connection, askedAt) }
        } while (mine == null && !isLast && number < MAX_PAGES)
        return when {
            mine != null -> Outcome.Done(mine.submittedAt)
            isLast -> Outcome.NotMine
            else -> Outcome.Unknown
        }
    }

    private fun User?.isMe(connection: Connection) = this?.id?.toString() == connection.account

    private fun Review.isSentBy(connection: Connection, after: Instant) =
        user.isMe(connection) && state != PENDING && submittedAt != null && submittedAt > after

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
            pageOf(size, number) + mapOf("q" to query, "sort" to "updated")
        )

    private fun Found.toItem(connection: Connection, tag: String, createdAt: Instant): InboxItem {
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
        val draft: Boolean = false,
        val user: User? = null,
        @SerialName("requested_reviewers") val reviewers: List<User> = emptyList(),
        @SerialName("closed_at") val closedAt: Instant? = null,
        val base: Base? = null
    )

    @Serializable
    private class Base(val repo: Repository? = null)

    @Serializable
    private class Repository(val archived: Boolean = false)

    @Serializable
    private class Review(
        val state: String,
        val user: User? = null,
        @SerialName("submitted_at") val submittedAt: Instant? = null
    ) {
        companion object {
            val list = ListSerializer(serializer())
        }
    }
}

private fun pageOf(size: Int, number: Int) =
    mapOf("per_page" to size.toString(), "page" to number.toString())

private val Login.headers: Map<String, String>
    get() = mapOf(
        HttpHeaders.Authorization to "Bearer ${token.value}",
        HttpHeaders.Accept to "application/vnd.github+json",
        "X-GitHub-Api-Version" to "2022-11-28"
    )
