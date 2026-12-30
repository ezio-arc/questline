package io.github.ezio4518.questline.core.analytics

import io.github.ezio4518.questline.core.data.SettingsRepository
import io.github.ezio4518.questline.core.data.StopSource
import io.github.ezio4518.questline.core.data.Stoppable
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlin.uuid.Uuid
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private const val TIMEOUT_MS = 20_000L

/** Events come in groups, such as after one command. They share a request. */
private val GATHER = 10.seconds
private val TRY_AGAIN = 5.minutes
private const val MOST_AT_ONCE = 100

/** For a long time offline. The oldest ones go first. */
private const val MOST_KEPT = 1_000

private const val SERVER_ERROR = 500

/**
 * What PostHog hears of the device with each event.
 *
 * @property build the version code.
 */
data class UsageSender(
    val version: String,
    val build: Int,
    val system: String,
    val systemVersion: String
)

/**
 * PostHog for a device that it has no library for. It only sends our own events. What is still
 * waiting when the app ends is lost.
 *
 * @param scope lives as long as the app.
 */
class PostHogOverHttp(
    sender: UsageSender,
    private val store: UsageNotesStore,
    private val settings: SettingsRepository,
    scope: CoroutineScope,
    private val clock: Clock = Clock.System,
    client: HttpClient = HttpClient()
) : Analytics,
    StopSource {
    private class Happened(val event: AnalyticsEvent, val at: Instant, val agreement: Int) {
        /** With it, PostHog counts an event once that it got twice. */
        val id = Uuid.random()
    }

    private val client = client.config {
        expectSuccess = false
        install(HttpTimeout) {
            requestTimeoutMillis = TIMEOUT_MS
            connectTimeoutMillis = TIMEOUT_MS
        }
    }
    private val facts = buildJsonObject {
        put("\$process_person_profile", false)
        put("\$geoip_disable", true)
        put("\$app_version", sender.version)
        put("\$app_build", sender.build)
        put("\$os", sender.system)
        put("\$os_version", sender.systemVersion)
    }

    private val waiting = Channel<Happened>(MOST_KEPT, BufferOverflow.DROP_OLDEST)
    private val oneAtATime = Mutex()

    /** Goes up when the user stops sharing. An event only counts under the one that it came in. */
    private val agreement = MutableStateFlow(0)
    private val flags = MutableStateFlow<Set<String>?>(null)

    override val stopped: Flow<Set<Stoppable>> = flags
        .onStart { if (flags.value == null) flags.value = store.read().flags }
        .filterNotNull()
        .map { on -> stopsFor(sender.build) { it in on } }

    init {
        scope.launch {
            while (true) {
                val events = mutableListOf(waiting.receive())
                delay(GATHER)
                while (events.size < MOST_AT_ONCE) {
                    events += waiting.tryReceive().getOrNull() ?: break
                }
                while (!isDone(events)) delay(TRY_AGAIN)
            }
        }
    }

    override fun track(event: AnalyticsEvent) {
        waiting.trySend(Happened(event, clock.now(), agreement.value))
    }

    override fun forgetWaiting() = agreement.update { it + 1 }

    override suspend fun refresh(): Boolean {
        val question = buildJsonObject {
            put("api_key", PostHogProject.TOKEN)
            put("distinct_id", ownId())
            put("geoip_disable", true)
        }
        val answer = ask("flags/?v=2", question)?.second?.toJson()
        val found = answer?.get("flags") as? JsonObject
        if (found == null || answer["errorsWhileComputingFlags"].isTrue || answer.isOverQuota) {
            return false
        }
        val on = found.filterValues { (it as? JsonObject)?.get("enabled").isTrue }.keys
        oneAtATime.withLock { store.write(store.read().copy(flags = on)) }
        flags.value = on
        return true
    }

    /** Also when the user stopped sharing meanwhile, or when PostHog can't read the [events]. */
    private suspend fun isDone(events: List<Happened>): Boolean {
        val wanted = events.filter { it.agreement == agreement.value }
        if (wanted.isEmpty() || !settings.settings.first().shareUsage) return true
        val id = ownId()
        val message = buildJsonObject {
            put("api_key", PostHogProject.TOKEN)
            put("batch", buildJsonArray { for (event in wanted) add(event.toJson(id)) })
        }
        val status = ask("batch/", message)?.first
        return status != null &&
            status.value < SERVER_ERROR &&
            status != HttpStatusCode.TooManyRequests
    }

    private fun Happened.toJson(sender: String) = buildJsonObject {
        put("event", event.name)
        put("uuid", id.toString())
        put("distinct_id", sender)
        put("timestamp", at.toString())
        put("properties", JsonObject(event.properties.mapValues { it.value.toJson() } + facts))
    }

    private suspend fun ownId(): String = oneAtATime.withLock {
        val notes = store.read()
        notes.id ?: Uuid.random().toString().also { store.write(notes.copy(id = it)) }
    }

    /** Null while offline. */
    private suspend fun ask(path: String, message: JsonObject): Pair<HttpStatusCode, String>? =
        try {
            val answer = client.post("${PostHogProject.HOST}/$path") {
                contentType(ContentType.Application.Json)
                setBody(message.toString())
            }
            answer.status to answer.bodyAsText()
        } catch (_: IOException) {
            null
        }
}

/** Null for a page in HTML, which a proxy on the way can send. */
private fun String.toJson(): JsonObject? = try {
    Json.parseToJsonElement(this) as? JsonObject
} catch (_: SerializationException) {
    null
}

/** PostHog leaves the flags out then and calls it no error. */
private val JsonObject.isOverQuota: Boolean
    get() = JsonPrimitive("feature_flags") in (get("quotaLimited") as? JsonArray).orEmpty()

private val JsonElement?.isTrue: Boolean get() = (this as? JsonPrimitive)?.booleanOrNull == true

private fun Any.toJson(): JsonPrimitive = when (this) {
    is Number -> JsonPrimitive(this)
    is Boolean -> JsonPrimitive(this)
    else -> JsonPrimitive(toString())
}
