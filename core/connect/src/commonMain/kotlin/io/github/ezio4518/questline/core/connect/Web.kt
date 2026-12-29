package io.github.ezio4518.questline.core.connect

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.request
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.http.isSuccess
import kotlinx.io.IOException
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

private const val TIMEOUT_MS = 20_000L

/** Enough for anybody's list, and an end for a service that always says there is more. */
internal const val MAX_PAGES = 5
internal const val PAGE_SIZE = 100

/** GitHub answers nobody without a name. */
private const val APP_NAME = "Questline"

private val VISIBLE = '!'..'~'

/** Asks a service for JSON. Every no is a [ConnectException], and none of them repeats the token. */
class Web(client: HttpClient = HttpClient()) {
    private val client = client.config {
        expectSuccess = false
        install(HttpTimeout) {
            requestTimeoutMillis = TIMEOUT_MS
            connectTimeoutMillis = TIMEOUT_MS
        }
    }

    /** @return null when the service has nothing at this address, or doesn't tell this user. */
    internal suspend fun <T> find(
        shape: DeserializationStrategy<T>,
        url: String,
        headers: Map<String, String> = emptyMap(),
        parameters: Map<String, String> = emptyMap()
    ): T? {
        val answer = ask(url, headers, parameters)
        if (answer.status == HttpStatusCode.NotFound) return null
        answer.problem?.let { throw ConnectException(it) }
        return try {
            json.decodeFromString(shape, answer.text)
        } catch (_: SerializationException) {
            // Its message has a part of the answer, so it isn't passed on.
            throw ConnectException(ConnectProblem.OTHER)
        }
    }

    internal suspend fun <T> get(
        shape: DeserializationStrategy<T>,
        url: String,
        headers: Map<String, String> = emptyMap(),
        parameters: Map<String, String> = emptyMap()
    ): T = find(shape, url, headers, parameters) ?: throw ConnectException(ConnectProblem.OTHER)

    private class Answer(val status: HttpStatusCode, val headers: Headers, val text: String)

    private suspend fun ask(
        url: String,
        headers: Map<String, String>,
        parameters: Map<String, String>
    ): Answer = try {
        val response = client.get(url) {
            header(HttpHeaders.UserAgent, APP_NAME)
            headers.forEach { (name, value) -> header(name, value) }
            parameters.forEach { (name, value) -> parameter(name, value) }
        }
        // Ktor leaves the login out when a redirect leads to another host, so its answer says nothing.
        if (response.request.url.host != Url(url).host) {
            throw ConnectException(ConnectProblem.MOVED)
        }
        Answer(response.status, response.headers, response.bodyAsText())
    } catch (e: IOException) {
        throw ConnectException(ConnectProblem.OFFLINE, e)
    }

    private val Answer.problem: ConnectProblem?
        get() = when {
            status.isSuccess() -> null
            // Jira says 401 for a token without the needed scope too, and tells it only in the text.
            status == HttpStatusCode.Unauthorized ->
                if ("scope" in text) ConnectProblem.NOT_ALLOWED else ConnectProblem.WRONG_TOKEN

            status == HttpStatusCode.Forbidden && !isLimited -> ConnectProblem.NOT_ALLOWED
            isLimited || status == HttpStatusCode.TooManyRequests -> ConnectProblem.BUSY
            status.value >= HttpStatusCode.InternalServerError.value -> ConnectProblem.DOWN
            else -> ConnectProblem.OTHER
        }

    /** GitHub says 403 for too many requests as well. */
    private val Answer.isLimited: Boolean
        get() = headers["x-ratelimit-remaining"] == "0" || headers[HttpHeaders.RetryAfter] != null

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
    }
}

/**
 * The token without the spaces that come along when it is copied. One with other characters can't be
 * right, and Ktor would repeat it in an error message.
 */
internal fun Login.cleaned(): Login {
    val clean = token.value.trim()
    if (clean.isEmpty() || clean.any { it !in VISIBLE }) {
        throw ConnectException(ConnectProblem.WRONG_TOKEN)
    }
    return copy(token = Secret(clean))
}
