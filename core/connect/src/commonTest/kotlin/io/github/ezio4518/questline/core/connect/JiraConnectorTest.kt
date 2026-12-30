package io.github.ezio4518.questline.core.connect

import io.github.ezio4518.questline.core.model.InboxSource
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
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
    "status":{"name":"x","statusCategory":{"key":"$category"}},"project":{"id":"9"},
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
        assertEquals("cloud-1/5b:asha", connection.account)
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
        fake.requests.clear()
        fake.put("$SITE/search/jql", """{"issues":[${issue(1)}],"nextPageToken":"more"}""")
        fake.answer = { request ->
            val isSecond = request.url.parameters["nextPageToken"] == "more"
            """{"issues":[${issue(2)}],"isLast":true}""".takeIf { isSecond }
        }

        val all = jira.openItems(connection)

        assertEquals(listOf("PLAT-1", "PLAT-2"), all.map { it.key })
        val searches = fake.requests.map { it.url.parameters }.filter { "jql" in it }
        assertEquals(listOf(null, "more"), searches.map { it["nextPageToken"] })
        for (asked in searches) {
            assertTrue("assignee = currentUser()" in asked["jql"].orEmpty())
            assertTrue("statusCategory != Done" in asked["jql"].orEmpty())
            assertTrue("summary" in asked["fields"].orEmpty())
        }

        val item = all.first()
        assertEquals("jira:cloud-1/1001", item.id.value)
        assertEquals(InboxSource.JIRA, item.source)
        assertEquals("PLAT-1", item.key)
        assertEquals("Item 1", item.title)
        assertEquals("https://acme.atlassian.net/browse/PLAT-1", item.url)
        assertEquals(listOf("Bug", "In Progress", "High"), item.tags)
        assertEquals(Instant.parse("2026-12-03T02:15:13.797Z"), item.createdAt)
    }

    @Test
    fun aListWithoutAnEndStopsSomewhere() = runTest {
        works(SITE)
        val connection = jira.connect(login)
        fake.put("$SITE/search/jql", """{"issues":[${issue(1)}],"nextPageToken":"more"}""")
        assertEquals(MAX_PAGES, jira.openItems(connection).size)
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
        assertEquals(Outcome.Unknown, jira.outcomeOf(item, connection))

        val table = mapOf(
            fields("done", "5b:asha") to Outcome.Done(),
            fields("done", null) to Outcome.Done(),
            fields("new", "5b:asha") to Outcome.StillOpen,
            fields("new", "5b:ravi") to Outcome.NotMine,
            fields("new", null) to Outcome.NotMine
        )
        for ((body, expected) in table) {
            fake.put("$SITE/issue/1001", body)
            assertEquals(expected, jira.outcomeOf(item, connection), body)
        }
        fake.put("$SITE/issue/1001", "", HttpStatusCode.BadGateway)
        assertEquals(ConnectProblem.DOWN, problemOf { jira.outcomeOf(item, connection) })
    }

    @Test
    fun jiraSaysWhenItWasDone() = runTest {
        works(SITE)
        val connection = jira.connect(login)
        val item = jira.openItems(connection).single()
        val status = """"status":{"name":"x","statusCategory":{"key":"done"}}"""
        val changed = """"statuscategorychangedate":"2026-12-03T07:45:13.797+0530""""
        val resolved = """"resolutiondate":"2026-12-01T07:45:13.797+0530""""

        suspend fun doneAt(vararg fields: String): Instant? {
            fake.put(
                "$SITE/issue/1001",
                """{"id":"1001","key":"PLAT-1","fields":{${fields.joinToString()}}}"""
            )
            return assertIs<Outcome.Done>(jira.outcomeOf(item, connection)).at
        }
        assertEquals(Instant.parse("2026-12-03T02:15:13.797Z"), doneAt(status, changed, resolved))
        assertEquals(Instant.parse("2026-12-01T02:15:13.797Z"), doneAt(status, resolved))
        assertNull(doneAt(status))
    }

    @Test
    fun nobodyCanFinishAnIssueOfAnArchivedProject() = runTest {
        works(SITE)
        val connection = jira.connect(login)
        val item = jira.openItems(connection).single()
        fake.put("$SITE/issue/1001", fields("new", "5b:asha"))
        fake.put("$SITE/project/9", """{"id":"9"}""")
        assertEquals(Outcome.StillOpen, jira.outcomeOf(item, connection))
        assertEquals(
            "true",
            fake.requests.last {
                "/issue/" in "${it.url}"
            }.url.parameters["failFast"]
        )

        fake.put("$SITE/project/9", """{"id":"9","archived":true}""")
        assertEquals(Outcome.NotMine, jira.outcomeOf(item, connection))
    }

    @Test
    fun aSiteWithoutJiraIsAWrongSite() = runTest {
        fake.put(TENANT, """{"cloudId":"cloud-1"}""")
        assertEquals(ConnectProblem.WRONG_SITE, problemOf { jira.connect(login) })
    }

    @Test
    fun aSiteThatHidesItsIdStillConnectsAndGetsItLater() = runTest {
        works(SITE)
        for (status in listOf(HttpStatusCode.NotFound, HttpStatusCode.Forbidden)) {
            fake.put(TENANT, "", status)
            val connection = jira.connect(login)
            assertEquals("acme/5b:asha", connection.account)
            assertEquals("jira:acme/1001", jira.openItems(connection).single().id.value)
            assertNull(jira.oldNames(connection))
            assertEquals(connection, jira.renewed(connection))
        }

        val old = jira.connect(login)
        works(SITE)
        val renewed = jira.renewed(old)
        assertEquals(jira.connect(login), renewed)
        val names = assertNotNull(jira.oldNames(renewed))
        assertEquals(old.account, names.account)
        val item = jira.openItems(old).single()
        assertEquals(jira.openItems(renewed).single().id, names.newId(item.id))
    }

    @Test
    fun aSiteWithANewNameKeepsItsIds() = runTest {
        works(SITE)
        val before = jira.connect(login)
        val new = "https://acme-new.atlassian.net"
        fake.put("$new/_edge/tenant_info", """{"cloudId":"cloud-1"}""")
        fake.put("$new/rest/api/3/myself", ASHA)
        fake.put("$new/rest/api/3/search/jql", """{"issues":[${issue(1)}],"isLast":true}""")

        val after = jira.connect(login.copy(site = "acme-new"))

        assertEquals(before.account, after.account)
        assertEquals(jira.openItems(before).single().id, jira.openItems(after).single().id)
    }

    @Test
    fun theOldNameOfASiteAsksForTheNewOne() = runTest {
        works(SITE)
        val moved = headersOf(HttpHeaders.Location, "https://acme-new.atlassian.net/myself")
        fake.put("$SITE/myself", "", HttpStatusCode.MovedPermanently, moved)
        fake.put("$CLOUD/myself", "", HttpStatusCode.Unauthorized)
        assertEquals(ConnectProblem.MOVED, problemOf { jira.connect(login) })

        works(CLOUD)
        assertEquals("cloud-1", jira.connect(login).cloudId)
    }
}
