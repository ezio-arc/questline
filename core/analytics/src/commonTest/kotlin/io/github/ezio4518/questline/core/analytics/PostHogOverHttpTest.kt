package io.github.ezio4518.questline.core.analytics

import io.github.ezio4518.questline.core.data.Stoppable
import io.github.ezio4518.questline.core.model.AppSettings
import io.github.ezio4518.questline.core.testing.FakeClock
import io.github.ezio4518.questline.core.testing.InMemorySettingsRepository
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

@OptIn(ExperimentalCoroutinesApi::class)
class PostHogOverHttpTest {
    private val clock = FakeClock(Instant.parse("2026-12-28T10:00:00Z"))
    private val settings = InMemorySettingsRepository(AppSettings(shareUsage = true))
    private val asked = mutableListOf<Pair<String, JsonObject>>()
    private var answer: () -> Pair<Int, String> = { 200 to "{}" }
    private val store = object : UsageNotesStore {
        var notes = UsageNotes()

        override suspend fun read() = notes

        override suspend fun write(notes: UsageNotes) {
            this.notes = notes
        }
    }

    private fun TestScope.postHog(): PostHogOverHttp {
        val engine = MockEngine.create {
            dispatcher = StandardTestDispatcher(testScheduler)
            addHandler { request ->
                val body = request.body.toByteArray().decodeToString()
                asked += request.url.toString() to Json.parseToJsonElement(body).jsonObject
                val (status, text) = answer()
                respond(text, HttpStatusCode.fromValue(status))
            }
        }
        return PostHogOverHttp(
            sender = UsageSender("1.0.7", 7, "macOS", "26.3.0"),
            store = store,
            settings = settings,
            scope = backgroundScope,
            clock = clock,
            client = HttpClient(engine)
        )
    }

    private fun event() = AnalyticsEvent(EventName.TASK_PUSHED) {
        put(Property.PUSH_COUNT, 2)
        put(Property.GRANTED, true)
        put(Property.TIER, Permission.CALENDAR)
    }

    private fun batch(request: Int) =
        asked[request].second.getValue("batch").jsonArray.map { it.jsonObject }

    @Test
    fun eventsOfOneMomentShareARequest() = runTest {
        val postHog = postHog()
        postHog.track(event())
        postHog.track(event())
        advanceTimeBy(11.seconds)

        val (url, body) = asked.single()
        assertEquals("https://eu.i.posthog.com/batch/", url)
        assertEquals(PostHogProject.TOKEN, body.getValue("api_key").jsonPrimitive.content)
        val (first, second) = batch(0)
        assertEquals("task_pushed", first.getValue("event").jsonPrimitive.content)
        assertEquals("2026-12-28T10:00:00Z", first.getValue("timestamp").jsonPrimitive.content)
        assertEquals(store.notes.id, first.getValue("distinct_id").jsonPrimitive.content)
        assertTrue(first["uuid"] != second["uuid"])
        assertEquals(
            mapOf(
                "push_count" to JsonPrimitive(2),
                "granted" to JsonPrimitive(true),
                "tier" to JsonPrimitive("calendar"),
                "\$process_person_profile" to JsonPrimitive(false),
                "\$geoip_disable" to JsonPrimitive(true),
                "\$app_version" to JsonPrimitive("1.0.7"),
                "\$app_build" to JsonPrimitive(7),
                "\$os" to JsonPrimitive("macOS"),
                "\$os_version" to JsonPrimitive("26.3.0")
            ),
            first.getValue("properties").jsonObject.toMap()
        )
    }

    @Test
    fun whatDidNotArriveIsSentAgainAsTheSameEvent() = runTest {
        answer = { if (asked.size < 3) throw IOException("offline") else 200 to "{}" }
        val postHog = postHog()
        postHog.track(event())
        advanceTimeBy(20.minutes)

        assertEquals(3, asked.size)
        assertEquals(1, (0..2).map { batch(it).single()["uuid"] }.toSet().size)
    }

    @Test
    fun anEventThatPostHogCannotReadIsNotSentForever() = runTest {
        answer = { 400 to "no" }
        postHog().track(event())
        advanceTimeBy(20.minutes)

        assertEquals(1, asked.size)
    }

    @Test
    fun nothingIsSentForAUserWhoStoppedSharing() = runTest {
        postHog().track(event())
        settings.update { it.copy(shareUsage = false) }
        advanceTimeBy(20.minutes)

        assertEquals(emptyList(), asked)
        assertNull(store.notes.id)
    }

    @Test
    fun whatWaitedIsNotSentWhenTheUserSharesAgain() = runTest {
        answer = { throw IOException("offline") }
        val postHog = postHog()
        postHog.track(event())
        advanceTimeBy(11.seconds)
        postHog.track(event())
        asked.clear()

        postHog.forgetWaiting()
        answer = { 200 to "{}" }
        advanceTimeBy(20.minutes)
        assertEquals(emptyList(), asked)

        postHog.track(event())
        advanceTimeBy(11.seconds)
        assertEquals(1, batch(0).size)
    }

    @Test
    fun aFlagStopsAPartAndStillDoesAfterARestart() = runTest {
        answer = {
            200 to """{"errorsWhileComputingFlags":false,"flags":{""" +
                """"stop-sync":{"key":"stop-sync","enabled":true},""" +
                """"stop-panel":{"key":"stop-panel","enabled":false}}}"""
        }
        val postHog = postHog()
        assertEquals(emptySet(), postHog.stopped.first())

        assertTrue(postHog.refresh())
        assertEquals("https://eu.i.posthog.com/flags/?v=2", asked.single().first)
        assertEquals(setOf(Stoppable.SYNC), postHog.stopped.first())
        assertEquals(setOf(Stoppable.SYNC), postHog().stopped.first())
    }

    @Test
    fun withoutAnAnswerTheLastStopsStay() = runTest {
        store.notes = UsageNotes(id = "me", flags = setOf("stop-sync-7"))
        val postHog = postHog()
        val answers = listOf<() -> Pair<Int, String>>(
            { throw IOException("offline") },
            { 200 to "<html>" },
            { 500 to "{}" },
            { 200 to """{"errorsWhileComputingFlags":true,"flags":{}}""" },
            { 200 to """{"flags":{},"quotaLimited":["feature_flags"]}""" }
        )
        for (next in answers) {
            answer = next
            assertFalse(postHog.refresh())
            assertEquals(setOf(Stoppable.SYNC), postHog.stopped.first())
        }
    }
}
