package io.github.ezio4518.questline.core.sync

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.yield
import kotlinx.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put

private val START = Instant.parse("2026-12-26T08:00:00Z")

private typealias Answer = suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData

class SupabaseTest {
    private class Memory(var saved: Session? = null) : SessionStore {
        override suspend fun read(): Session? {
            yield()
            return saved
        }

        override suspend fun write(session: Session?) {
            saved = session
        }
    }

    private var now = START
    private val clock = object : Clock {
        override fun now() = now
    }
    private val asked = mutableListOf<HttpRequestData>()
    private val memory = Memory()
    private var logins = 0
    private var rest: Answer = { respond("[]") }
    private var auth: Answer = { respond(login("access${++logins}")) }
    private val supabase = Supabase(Backend("https://quest.test", "public-key")) {
        HttpClient(
            MockEngine { request ->
                asked += request
                yield()
                if ("/auth/" in request.url.encodedPath) auth(request) else rest(request)
            }
        )
    }
    private val account = Account(supabase, memory, clock)
    private val client = SupabaseSyncClient(supabase, account, "me")

    private fun login(token: String) =
        """{"access_token":"$token","token_type":"bearer","expires_in":3600,""" +
            """"refresh_token":"next-$token","user":{"id":"me","email":"a@b.c","role":"x"}}"""

    private fun MockRequestHandleScope.refuse(status: Int, code: String) =
        respond("""{"code":$status,"error_code":"$code"}""", HttpStatusCode.fromValue(status))

    private val HttpRequestData.token get() = headers["Authorization"]?.removePrefix("Bearer ")

    private suspend fun HttpRequestData.json(): JsonObject =
        Json.parseToJsonElement(body.toByteArray().decodeToString()).jsonObject

    private suspend fun signIn() = account.signIn(GoogleProof.Token("google-token", "nonce"))

    private suspend fun problem(block: suspend () -> Unit) =
        assertFailsWith<SyncException> { block() }.problem

    @Test
    fun aLoginIsKeptAndUsed() = runTest {
        assertEquals(User("me", "a@b.c"), signIn())

        val sent = asked.single()
        assertEquals("/auth/v1/token?grant_type=id_token", sent.url.encodedPathAndQuery)
        assertEquals("public-key", sent.headers["apikey"])
        val proof = """{"provider":"google","id_token":"google-token","nonce":"nonce"}"""
        assertEquals(Json.parseToJsonElement(proof), sent.json())
        client.pull(0)
        assertEquals("access1", asked.last().token)
        assertEquals("me", Account(supabase, memory, clock).session.first()?.userId)
        assertFalse("access1" in "${memory.saved}", "The token must not get into a log")
    }

    @Test
    fun aBrowserSignsInWithACode() = runTest {
        val account = Account(supabase, memory, clock)
        val page = Url(supabase.googlePage("challenge", "questline://login"))
        assertEquals("questline://login", page.parameters["redirect_to"])
        assertEquals("challenge", page.parameters["code_challenge"])
        assertEquals("s256", page.parameters["code_challenge_method"])

        account.signIn(GoogleProof.Code("code", "verifier"))

        val sent = asked.single()
        assertEquals("/auth/v1/token?grant_type=pkce", sent.url.encodedPathAndQuery)
        val proof = """{"auth_code":"code","code_verifier":"verifier"}"""
        assertEquals(Json.parseToJsonElement(proof), sent.json())
        assertEquals("access1", memory.saved?.accessToken)
    }

    @Test
    fun aTokenThatEndsIsRenewedOnceForAllCallers() = runTest {
        signIn()
        now += 1.hours - 30.seconds

        List(5) { async { client.pull(0) } }.awaitAll()

        val renewals = asked.filter { "refresh_token" in it.url.encodedPathAndQuery }
        assertEquals(
            "next-access1",
            renewals.single().json()["refresh_token"]?.jsonPrimitive?.content
        )
        assertEquals("access2", asked.last().token)
        assertEquals("next-access2", memory.saved?.refreshToken)
    }

    @Test
    fun aTokenThatTheServerRefusesIsRenewedOnce() = runTest {
        signIn()
        rest = { if (it.token == "access1") refuse(401, "PGRST301") else respond("[]") }
        client.pull(0)
        assertEquals("access2", memory.saved?.accessToken)

        rest = { refuse(401, "PGRST301") }
        assertEquals(SyncProblem.OTHER, problem { client.pull(0) })
        assertEquals(3, logins)
        assertFalse(memory.saved!!.isOver)
    }

    @Test
    fun aLoginThatIsOverIsRememberedAndNotTriedAgain() = runTest {
        signIn()
        now += 2.hours
        auth = { refuse(400, "refresh_token_not_found") }

        assertEquals(SyncProblem.SIGNED_OUT, problem { client.pull(0) })
        val requests = asked.size
        assertEquals(SyncProblem.SIGNED_OUT, problem { client.pull(0) })

        assertEquals(requests, asked.size)
        assertEquals("a@b.c", memory.saved?.email)
        assertTrue(memory.saved!!.isOver)
        auth = { respond(login("new")) }
        signIn()
        client.pull(0)
        assertFalse(memory.saved!!.isOver)
    }

    @Test
    fun troubleOfTheServerEndsNoLogin() = runTest {
        signIn()
        now += 2.hours
        val troubles = listOf<Pair<SyncProblem, Answer>>(
            SyncProblem.OFFLINE to { throw IOException("no network") },
            SyncProblem.OTHER to { refuse(500, "unexpected_failure") },
            SyncProblem.OTHER to { refuse(429, "over_request_rate_limit") },
            SyncProblem.OTHER to
                { respond("""{"message":"Invalid"}""", HttpStatusCode.Unauthorized) },
            SyncProblem.OTHER to { respond("<html>Hotel Wi-Fi</html>") },
            SyncProblem.OTHER to { respond("""{"hello":"access9"}""") }
        )
        for ((problem, answer) in troubles) {
            auth = answer
            assertEquals(problem, problem { client.pull(0) })
        }
        auth = { respond(login("later")) }
        client.pull(0)
        assertEquals("later", memory.saved?.accessToken)
    }

    @Test
    fun aPushAfterTheAccountWasDeletedElsewhereEndsTheLogin() = runTest {
        signIn()
        rest = { refuse(409, "23503") }
        auth = { refuse(403, "user_not_found") }
        val row = SyncRow(RowKey("task", "a"), JsonObject(emptyMap()))

        assertEquals(SyncProblem.SIGNED_OUT, problem { client.push(0, listOf(row)) })
    }

    @Test
    fun aSyncDoesNotGoOnInTheAccountOfAnotherUser() = runTest {
        signIn()
        val requests = asked.size
        val other = SupabaseSyncClient(supabase, account, "somebody else")

        assertEquals(SyncProblem.SIGNED_OUT, problem { other.pull(0) })
        assertEquals(requests, asked.size)
    }

    @Test
    fun signingOutWorksOfflineToo() = runTest {
        signIn()
        auth = { throw IOException("no network") }

        val ended = assertNotNull(account.signOut())
        assertNull(memory.saved)
        account.logOut(ended)

        assertNull(account.session.first())
        assertEquals("/auth/v1/logout?scope=local", asked.last().url.encodedPathAndQuery)
        assertEquals(SyncProblem.SIGNED_OUT, problem { client.pull(0) })
    }

    @Test
    fun theLoginStaysWhenTheDeviceIsNotReadyToLeave() = runTest {
        signIn()
        assertNull(account.signOut(leave = { false }))
        assertEquals("me", account.session.first()?.userId)
    }

    @Test
    fun anotherAccountTakesThePlaceOfTheOldOneOnlyWhenItIsWanted() = runTest {
        signIn()
        val old = memory.saved
        auth = { respond(login("other").replace(""""id":"me"""", """"id":"you"""")) }
        val asksFor = mutableListOf<String>()
        suspend fun signInAs(isWanted: Boolean) =
            account.signIn(GoogleProof.Token("google-token", "nonce")) { user ->
                asksFor += user.id
                isWanted
            }

        assertNull(signInAs(isWanted = false))
        assertEquals(old, memory.saved)
        assertEquals("/auth/v1/logout?scope=local", asked.last().url.encodedPathAndQuery)

        assertEquals("you", signInAs(isWanted = true)?.id)
        assertEquals("you", memory.saved?.userId)
        assertEquals(listOf("you", "you"), asksFor)
    }

    /** The server refuses the old token, and the login would live on there. */
    @Test
    fun signingOutAfterALongTimeRenewsTheTokenFirst() = runTest {
        signIn()
        now += 2.hours

        account.logOut(assertNotNull(account.signOut()))

        assertEquals("/auth/v1/logout?scope=local", asked.last().url.encodedPathAndQuery)
        assertEquals("access2", asked.last().token)
        assertNull(memory.saved)
    }

    @Test
    fun theLoginIsThereWhileTheServerTakesItsTime() = runTest {
        signIn()
        now += 2.hours
        val answer = CompletableDeferred<Unit>()
        auth = {
            answer.await()
            respond(login("late"))
        }
        val account = Account(supabase, memory, clock)
        val call = launch { SupabaseSyncClient(supabase, account, "me").pull(0) }
        testScheduler.runCurrent()

        assertEquals("me", withTimeoutOrNull(1.seconds) { account.session.first() }?.userId)

        answer.complete(Unit)
        call.join()
    }

    @Test
    fun theHeadNamesItsCountWhenTheServerKnowsIt() = runTest {
        signIn()
        rest = { respond("""[{"user_id":"me","revision":7}]""") }
        assertEquals(Head(7), client.newest())

        rest = { respond("""[{"user_id":"me","revision":7,"epoch":"a-b"}]""") }
        assertEquals(Head(7, count = "a-b"), client.newest())
        assertTrue(client.newest().startedAgainSince(Head(7, count = "c-d")))
        assertFalse(client.newest().startedAgainSince(Head(5)))
    }

    @Test
    fun anAccountThatCannotBeDeletedStaysSignedIn() = runTest {
        signIn()
        rest = { throw IOException("no network") }
        assertEquals(SyncProblem.OFFLINE, problem { account.delete() })
        assertEquals("me", memory.saved?.userId)

        rest = { respond("", HttpStatusCode.NoContent) }
        account.delete()
        assertNull(memory.saved)
        assertEquals("/rest/v1/rpc/delete_account", asked.last().url.encodedPath)
    }

    @Test
    fun theLastSyncStaysWithItsAccount() = runTest {
        signIn()
        account.synced("me", START)
        account.synced("somebody else", START + 1.hours)
        now += 2.hours
        client.pull(0)
        assertEquals(START, memory.saved?.syncedAt)
        signIn()
        assertEquals(START, memory.saved?.syncedAt)
    }

    @Test
    fun aPushSendsTheRowsAndReadsTheRevision() = runTest {
        signIn()
        val row = SyncRow(RowKey("task", "a"), buildJsonObject { put("title", "“Visa” 🛂") })
        rest = { respond("7") }
        assertEquals(7, client.push(6, listOf(row)))

        val change = """{"kind":"task","id":"a","body":{"title":"“Visa” 🛂"}}"""
        val sent = """{"known_revision":6,"changes":[$change]}"""
        assertEquals(Json.parseToJsonElement(sent), asked.last().json())
        rest = { respond("null") }
        assertNull(client.push(6, listOf(row)))
    }

    /** Answers as the database does. [rows] are pairs of an id and a revision. */
    private fun serve(rows: () -> List<Pair<String, Long>>): Answer = { request ->
        val asks = request.url.parameters
        if (request.url.encodedPath.endsWith("sync_head")) {
            respond(rows().maxOfOrNull { it.second }?.let { """[{"revision":$it}]""" } ?: "[]")
        } else {
            val after = asks["revision"]!!.removePrefix("gt.").toLong()
            val page = rows().filter { it.second > after }
                .sortedWith(compareBy({ it.second }, { it.first }))
                .take(asks["limit"]!!.toInt())
            respond(
                page.joinToString(prefix = "[", postfix = "]") { (id, revision) ->
                    """{"kind":"task","id":"$id","revision":$revision,"body":{"at":$revision}}"""
                }
            )
        }
    }

    @Test
    fun manyRowsComeInPagesWithoutAGap() = runTest {
        signIn()
        val rows = List(2600) { "t$it" to 1L + it / 400 }
        rest = serve { rows }

        val pull = client.pull(0)

        assertEquals(rows.map { it.first }.toSet(), pull.rows.map { it.key.id }.toSet())
        assertEquals(2600, pull.rows.size)
        assertEquals(7, pull.revision)
        assertEquals(Pull(emptyList(), 7), client.pull(7))
    }

    @Test
    fun exactlyOnePageIsNotCutOff() = runTest {
        signIn()
        rest = serve { List(PAGE) { "t$it" to 1L + it / 500 } }

        assertEquals(PAGE, client.pull(0).rows.size)
    }

    @Test
    fun aRowThatChangesBetweenTwoPagesComesOnceAndNew() = runTest {
        signIn()
        var pages = 0
        rest = serve {
            val changed = if (pages++ == 0) 1L else 9L
            List(1500) { "t$it" to if (it == 0) changed else 1L + it / 400 }
        }

        val pull = client.pull(0)

        assertEquals(1500, pull.rows.size)
        val body = pull.rows.single { it.key.id == "t0" }.body
        assertEquals(9, (body["at"] as JsonPrimitive).long)
        assertEquals(9, pull.revision)
    }

    @Test
    fun anEmptyAccountIsAtRevisionZero() = runTest {
        signIn()
        assertEquals(Pull(emptyList(), 0), client.pull(0))
    }
}
