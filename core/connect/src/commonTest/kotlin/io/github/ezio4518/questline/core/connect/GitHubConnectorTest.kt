package io.github.ezio4518.questline.core.connect

import io.github.ezio4518.questline.core.model.InboxSource
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest

private const val API = "https://api.github.com"
private const val SEARCH = "$API/search/issues"
private const val PULL = "$API/repos/acme/app/pulls/48"
private const val ASHA = """{"id":7,"login":"asha-codes"}"""
private const val RAVI = """{"id":8,"login":"ravi"}"""
private const val NONE = """{"total_count":0,"items":[]}"""

private val NOW = Instant.parse("2026-12-24T12:00:00Z")

private fun found(number: Int, owner: String = "acme") = """{"id":90$number,"number":$number,
    "title":"Pull $number","repository_url":"$API/repos/$owner/app","created_at":"2026-12-03T07:45:13Z","state":"open"}"""

private fun pull(state: String, author: String, reviewers: String = "", more: String = "") =
    """{"state":"$state","user":$author,"requested_reviewers":[$reviewers]$more}"""

private fun review(state: String, user: String, at: String = "2026-12-24T13:00:00Z") =
    """{"state":"$state","user":$user,"submitted_at":"$at"}"""

private class FixedClock(private val instant: Instant) : Clock {
    override fun now() = instant
}

class GitHubConnectorTest {
    private val fake = FakeWeb().apply {
        put("$API/user", ASHA)
        put(SEARCH, NONE)
    }
    private val github = GitHubConnector(fake.web, FixedClock(NOW))
    private val login = Login(Secret("made-up"))

    private fun FakeWeb.queries() = requests.mapNotNull { it.url.parameters["q"] }

    @Test
    fun aLoginIsCheckedWithTheTokenInTheHeader() = runTest {
        val connection = github.connect(login)
        assertEquals("7", connection.account)
        assertEquals("asha-codes", connection.name)
        for (asked in fake.requests) {
            assertEquals("Bearer made-up", asked.headers[HttpHeaders.Authorization])
            assertTrue("made-up" !in asked.url.toString())
        }

        fake.put("$API/user", "", HttpStatusCode.Unauthorized)
        assertEquals(ConnectProblem.WRONG_TOKEN, problemOf { github.connect(login) })
    }

    @Test
    fun reviewsAndOwnPullRequestsBecomeItems() = runTest {
        val connection = github.connect(login)
        fake.requests.clear()
        fake.answer = { request ->
            val query = request.url.parameters["q"].orEmpty()
            when {
                "user-review-requested:@me" in query -> """{"items":[${found(48)}]}"""
                "author:@me" in query -> """{"items":[${found(49, "asha_acme")}]}"""
                else -> null
            }
        }

        val (review, own) = github.openItems(connection)

        assertEquals(listOf("app", "Review"), review.tags)
        assertEquals(listOf("app", "My PR"), own.tags)
        assertEquals("github:7/9048", review.id.value)
        assertEquals(InboxSource.GITHUB, review.source)
        assertEquals("acme/app#48", review.key)
        assertEquals("https://github.com/acme/app/pull/48", review.url)
        assertEquals(NOW, review.createdAt)
        assertEquals("asha_acme/app#49", own.key)
        assertEquals(Instant.parse("2026-12-03T07:45:13Z"), own.createdAt)
        val queries = fake.queries()
        assertEquals(2, queries.size)
        assertTrue(queries.all { "is:pr is:open draft:false" in it })
    }

    @Test
    fun aFullPageIsFollowedByTheNext() = runTest {
        val connection = github.connect(login)
        fake.put(SEARCH, """{"items":[${(1..PAGE_SIZE).joinToString { found(it) }}]}""")
        // This fake gives the same page for ever.
        fake.requests.clear()
        assertEquals(2 * MAX_PAGES * PAGE_SIZE, github.openItems(connection).size)
        val pages = fake.requests.groupBy({ it.url.parameters["q"] }, { it.url.parameters["page"] })
        assertEquals(2, pages.size)
        assertTrue(pages.values.all { it == (1..MAX_PAGES).map(Int::toString) })
    }

    @Test
    fun onlyAClearAnswerIsDone() = runTest {
        val connection = github.connect(login)
        fake.put(SEARCH, """{"items":[${found(48)}]}""")
        val item = github.openItems(connection).first()
        assertEquals(Outcome.Unknown, github.outcomeOf(item, connection))

        suspend fun outcome(pull: String, reviews: String = ""): Outcome {
            fake.put(PULL, pull)
            fake.put("$PULL/reviews", "[$reviews]")
            return github.outcomeOf(item, connection)
        }
        val mine = review("APPROVED", ASHA)
        val other = review("APPROVED", RAVI)
        val at = Instant.parse("2026-12-24T13:00:00Z")
        val closed = ""","closed_at":"2026-12-24T13:00:00Z""""
        val archived = ""","base":{"repo":{"archived":true}}"""

        assertEquals(Outcome.Done(), outcome(pull("closed", RAVI)))
        assertEquals(Outcome.Done(at), outcome(pull("closed", RAVI, more = closed)))
        assertEquals(Outcome.StillOpen, outcome(pull("open", ASHA)))
        assertEquals(Outcome.NotMine, outcome(pull("open", ASHA, more = archived)))
        assertEquals(Outcome.StillOpen, outcome(pull("open", RAVI, ASHA), mine))
        assertEquals(Outcome.Done(at), outcome(pull("open", RAVI), "$other,$mine"))
        val begun = """{"state":"PENDING","user":$ASHA}"""
        assertEquals(Outcome.NotMine, outcome(pull("open", RAVI), "$other,$begun"))
        assertEquals(
            Outcome.Unknown,
            github.outcomeOf(item.copy(key = "acme/..#48"), connection)
        )
    }

    @Test
    fun aDraftIsNoWorkUntilItIsReady() = runTest {
        val connection = github.connect(login)
        fake.put(SEARCH, """{"items":[${found(48)}]}""")
        val item = github.openItems(connection).first()
        val draft = ""","draft":true"""
        val reviewedAt = Instant.parse("2026-12-24T13:00:00Z")

        for (mine in listOf(pull("open", ASHA, more = draft), pull("open", RAVI, ASHA, draft))) {
            fake.put(PULL, mine)
            assertEquals(Outcome.NotMine, github.outcomeOf(item, connection))
        }

        fake.put("$PULL/reviews", "[${review("APPROVED", ASHA)}]")
        fake.put(PULL, pull("open", RAVI, more = draft))
        assertEquals(Outcome.Done(reviewedAt), github.outcomeOf(item, connection))
        fake.put(PULL, pull("closed", ASHA, more = draft))
        assertEquals(Outcome.Done(), github.outcomeOf(item, connection))
    }

    @Test
    fun aReviewOfAnEarlierRequestIsNotDone() = runTest {
        val connection = github.connect(login)
        fake.put(SEARCH, """{"items":[${found(48)}]}""")
        val item = github.openItems(connection).first()
        fake.put(PULL, pull("open", RAVI))

        fake.put("$PULL/reviews", "[${review("APPROVED", ASHA, "2026-12-20T10:00:00Z")}]")
        assertEquals(Outcome.NotMine, github.outcomeOf(item, connection))
        fake.put("$PULL/reviews", "[${review("APPROVED", ASHA, "2026-12-24T11:59:00Z")}]")
        assertIs<Outcome.Done>(github.outcomeOf(item, connection))
    }

    @Test
    fun aReviewBehindTheFirstPageCounts() = runTest {
        val connection = github.connect(login)
        fake.put(SEARCH, """{"items":[${found(48)}]}""")
        val item = github.openItems(connection).first()
        fake.put(PULL, pull("open", RAVI))
        val full = List(PAGE_SIZE) { review("COMMENTED", RAVI) }.joinToString()
        fake.put("$PULL/reviews", "[$full]")
        assertEquals(Outcome.Unknown, github.outcomeOf(item, connection))

        fake.answer = { request ->
            "[${review("APPROVED", ASHA)}]".takeIf {
                request.url.encodedPath.endsWith("/reviews") &&
                    request.url.parameters["page"] == "2"
            }
        }
        assertIs<Outcome.Done>(github.outcomeOf(item, connection))
    }
}
