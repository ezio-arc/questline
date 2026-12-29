package io.github.ezio4518.questline.core.connect

import io.github.ezio4518.questline.core.model.InboxSource
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest

private const val API = "https://api.github.com"
private const val SEARCH = "$API/search/issues"
private const val PULL = "$API/repos/acme/app/pulls/48"
private const val ASHA = """{"id":7,"login":"asha-codes"}"""
private const val RAVI = """{"id":8,"login":"ravi"}"""
private const val NONE = """{"total_count":0,"items":[]}"""

private fun found(number: Int) = """{"id":90$number,"number":$number,"title":"Pull $number",
    "repository_url":"$API/repos/acme/app","created_at":"2026-12-03T07:45:13Z","state":"open"}"""

private fun pull(state: String, author: String, reviewers: String = "") =
    """{"state":"$state","user":$author,"requested_reviewers":[$reviewers]}"""

class GitHubConnectorTest {
    private val fake = FakeWeb().apply {
        put("$API/user", ASHA)
        put(SEARCH, NONE)
    }
    private val github = GitHubConnector(fake.web)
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
        fake.put(SEARCH, """{"items":[${found(48)}]}""")

        val (review, own) = github.openItems(connection)

        assertEquals(listOf("app", "Review"), review.tags)
        assertEquals(listOf("app", "My PR"), own.tags)
        assertEquals("github:7/9048", review.id.value)
        assertEquals(InboxSource.GITHUB, review.source)
        assertEquals("acme/app#48", review.key)
        assertEquals("https://github.com/acme/app/pull/48", review.url)
        assertEquals(Instant.parse("2026-12-03T07:45:13Z"), review.createdAt)
        val queries = fake.queries()
        assertEquals(2, queries.size)
        assertTrue(queries.all { "is:pr" in it && "is:open" in it })
    }

    @Test
    fun aFullPageIsFollowedByTheNext() = runTest {
        val connection = github.connect(login)
        fake.put(SEARCH, """{"items":[${(1..PAGE_SIZE).joinToString { found(it) }}]}""")
        // This fake gives the same page for ever.
        assertEquals(2 * MAX_PAGES * PAGE_SIZE, github.openItems(connection).size)
    }

    @Test
    fun onlyAClearAnswerIsDone() = runTest {
        val connection = github.connect(login)
        fake.put(SEARCH, """{"items":[${found(48)}]}""")
        val item = github.openItems(connection).first()
        assertEquals(Outcome.UNKNOWN, github.outcomeOf(item, connection))

        suspend fun outcome(pull: String, reviews: String = ""): Outcome {
            fake.put(PULL, pull)
            fake.put("$PULL/reviews", "[$reviews]")
            return github.outcomeOf(item, connection)
        }
        val mine = """{"state":"APPROVED","user":$ASHA}"""
        val begun = """{"state":"PENDING","user":$ASHA}"""
        val other = """{"state":"APPROVED","user":$RAVI}"""

        assertEquals(Outcome.DONE, outcome(pull("closed", RAVI)))
        assertEquals(Outcome.STILL_OPEN, outcome(pull("open", ASHA)))
        assertEquals(Outcome.STILL_OPEN, outcome(pull("open", RAVI, ASHA), mine))
        assertEquals(Outcome.DONE, outcome(pull("open", RAVI), "$other,$mine"))
        assertEquals(Outcome.NOT_MINE, outcome(pull("open", RAVI), "$other,$begun"))
        assertEquals(
            Outcome.UNKNOWN,
            github.outcomeOf(item.copy(key = "acme/..#48"), connection)
        )
    }
}
