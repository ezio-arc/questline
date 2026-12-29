package io.github.ezio4518.questline.core.connect

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.Headers
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.assertFailsWith
import kotlinx.io.IOException

/** Every address gives 404 until a test puts something there. */
internal class FakeWeb {
    private class Answer(val body: String, val status: HttpStatusCode, val headers: Headers)

    private val answers = mutableMapOf<String, Answer>()
    val requests = mutableListOf<HttpRequestData>()
    var isOnline = true

    /** Comes before what [put] gave. Null leaves the answer to that. */
    var answer: (HttpRequestData) -> String? = { null }

    val web = Web(
        HttpClient(
            MockEngine { request ->
                if (!isOnline) throw IOException("no network")
                requests += request
                val address = request.url.toString()
                answer(request)?.let { return@MockEngine respond(it) }
                val answer = answers[address] ?: answers[address.substringBefore('?')]
                    ?: Answer("{}", HttpStatusCode.NotFound, headersOf())
                respond(answer.body, answer.status, answer.headers)
            }
        )
    )

    /** @param address with its parameters, or without them for any. */
    fun put(
        address: String,
        body: String,
        status: HttpStatusCode = HttpStatusCode.OK,
        headers: Headers = headersOf()
    ) {
        answers[address] = Answer(body, status, headers)
    }
}

internal suspend fun problemOf(block: suspend () -> Unit): ConnectProblem =
    assertFailsWith<ConnectException> { block() }.problem
