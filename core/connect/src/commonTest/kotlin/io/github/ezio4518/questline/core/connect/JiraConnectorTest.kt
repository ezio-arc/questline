package io.github.ezio4518.questline.core.connect

import io.github.ezio4518.questline.core.model.InboxSource
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest

private const val TENANT = "https://acme.atlassian.net/_edge/tenant_info"
private const val SITE = "https://acme.atlassian.net/rest/api/3"
private const val CLOUD = "https://api.atlassian.com/ex/jira/cloud-1/rest/api/3"
private const val ASHA = """{"accountId":"5b:asha","displayName":"Asha Rao","active":true}"""

private fun issue(number: Int) = """{"id":"100$number","key":"PLAT-$number","fields":{
    "summary":"Item $number","created":"2026-12-03T07:45:13.797+0530",
    "issuetype":{"name":"Bug","subtask":false},"priority":{"name":"High"},
    "status":{"name":"In Progress","statusCategory":{"id":4,"key":"indeterminate"}}}}"""

private fun fields(category: String, assignee: String?) = """{"id":"1001","key":"PLAT-1","fields":{
    "status":{"name":"x","statusCategory":{"key":"$category"}},
    "assignee":${assignee?.let { """{"accountId":"$it"}""" }}}}"""

class JiraConnectorTest {
    private val fake = FakeWeb()
    private val jira = JiraConnector(fake.web)
    private val login = Login(Secret(" made-up "), "https://Acme.atlassian.net/jira", " a@b.c ")

    private fun works(at: String) {
        fake.put(TENANT, """{"cloudId":"cloud-1"}""")
        fake.put("$at/myself", ASHA)
        fake.put("$at/search/jql", """{"issues":[${issue(1)}],"isLast":true}""")
    }

    @Test
    fun aTokenWithScopesUsesTheAddressOfAtlassian() = runTest {
        works(CLOUD)
        fake.put("$SITE/myself", "", HttpStatusCode.Unauthorized)

        val connection = jira.connect(login)

        assertEquals("cloud-1", connection.cloudId)
        assertEquals("acme/5b:asha", connection.account)
        assertEquals("Asha Rao", connection.name)
        val asked = fake.requests.last()
        assertTrue(asked.url.toString().startsWith("$CLOUD/search/jql"))
        val both = Base64.encode("a@b.c:made-up".encodeToByteArray())
        assertEquals("Basic $both", asked.headers[HttpHeaders.Authorization])
        assertNull(fake.requests.first().headers[HttpHeaders.Authorization])
    }

    @Test
    fun aTokenWithoutScopesUsesTheSite() = runTest {
        works(SITE)
        assertNull(jira.connect(login).cloudId)
    }

    @Test
    fun everyWrongLoginHasItsProblem() = runTest {
        assertEquals(ConnectProblem.WRONG_SITE, problemOf { jira.connect(login) })
        works(CLOUD)
        for (address in listOf(SITE, CLOUD)) {
            fake.put("$address/myself", "", HttpStatusCode.Unauthorized)
        }
        assertEquals(ConnectProblem.WRONG_TOKEN, problemOf { jira.connect(login) })
        works(SITE)
        fake.put("$SITE/search/jql", "", HttpStatusCode.Forbidden)
        assertEquals(ConnectProblem.NOT_ALLOWED, problemOf { jira.connect(login) })
    }

    @Test
    fun theTokenGoesToNoOtherHost() = runTest {
        for (typed in listOf(
            "acme",
            "acme.atlassian.net",
            "HTTPS://acme.atlassian.net/browse/A-1"
        )) {
            assertEquals("acme", siteOf(typed), typed)
        }
        val others = listOf(
            "",
            "evil.example.com",
            "acme.atlassian.net.evil.com",
            "evil.com#.atlassian.net",
            "me@evil.com"
        )
        for (typed in others) {
            assertNull(siteOf(typed), typed)
            assertEquals(
                ConnectProblem.WRONG_SITE,
                problemOf { jira.connect(login.copy(site = typed)) }
            )
        }
        assertEquals(emptyList(), fake.requests)
    }

    @Test
    fun allPagesBecomeItems() = runTest {
        works(SITE)
        val connection = jira.connect(login)
        fake.put("$SITE/search/jql", """{"issues":[${issue(1)}],"nextPageToken":"more"}""")
        val first = jira.openItems(connection)
        // This fake gives the same page for ever.
        assertEquals(MAX_PAGES, first.size)

        val item = first.first()
        assertEquals("jira:acme/1001", item.id.value)
        assertEquals(InboxSource.JIRA, item.source)
        assertEquals("PLAT-1", item.key)
        assertEquals("Item 1", item.title)
        assertEquals("https://acme.atlassian.net/browse/PLAT-1", item.url)
        assertEquals(listOf("Bug", "In Progress", "High"), item.tags)
        assertEquals(Instant.parse("2026-12-03T02:15:13.797Z"), item.createdAt)
    }

    @Test
    fun anEndedTokenIsNotAnEmptyList() = runTest {
        works(SITE)
        val connection = jira.connect(login)
        fake.put("$SITE/myself", "", HttpStatusCode.Unauthorized)
        fake.put("$SITE/search/jql", """{"issues":[]}""")
        assertEquals(ConnectProblem.WRONG_TOKEN, problemOf { jira.openItems(connection) })
    }

    @Test
    fun onlyAClearAnswerIsDone() = runTest {
        works(SITE)
        val connection = jira.connect(login)
        val item = jira.openItems(connection).single()
        assertEquals(Outcome.UNKNOWN, jira.outcomeOf(item, connection))

        val table = mapOf(
            fields("done", "5b:asha") to Outcome.DONE,
            fields("done", null) to Outcome.DONE,
            fields("new", "5b:asha") to Outcome.STILL_OPEN,
            fields("new", "5b:ravi") to Outcome.NOT_MINE,
            fields("new", null) to Outcome.NOT_MINE
        )
        for ((body, expected) in table) {
            fake.put("$SITE/issue/1001", body)
            assertEquals(expected, jira.outcomeOf(item, connection), body)
        }
        fake.put("$SITE/issue/1001", "", HttpStatusCode.BadGateway)
        assertEquals(ConnectProblem.BUSY, problemOf { jira.outcomeOf(item, connection) })
    }
}
