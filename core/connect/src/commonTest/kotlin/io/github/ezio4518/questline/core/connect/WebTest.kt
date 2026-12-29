package io.github.ezio4518.questline.core.connect

import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.builtins.serializer

private const val PAGE = "https://example.com/page"

class WebTest {
    private val fake = FakeWeb()

    private suspend fun problem() = problemOf { fake.web.find(String.serializer(), PAGE) }

    @Test
    fun everyNoHasItsProblem() = runTest {
        val table = mapOf(
            HttpStatusCode.Unauthorized to ConnectProblem.WRONG_TOKEN,
            HttpStatusCode.Forbidden to ConnectProblem.NOT_ALLOWED,
            HttpStatusCode.TooManyRequests to ConnectProblem.BUSY,
            HttpStatusCode.BadGateway to ConnectProblem.DOWN,
            HttpStatusCode.BadRequest to ConnectProblem.OTHER
        )
        for ((status, expected) in table) {
            fake.put(PAGE, "{}", status)
            assertEquals(expected, problem(), "$status")
        }

        val limited = headersOf("x-ratelimit-remaining", "0")
        fake.put(PAGE, "{}", HttpStatusCode.Forbidden, limited)
        assertEquals(ConnectProblem.BUSY, problem())
        fake.put(PAGE, """{"message":"scope does not match"}""", HttpStatusCode.Unauthorized)
        assertEquals(ConnectProblem.NOT_ALLOWED, problem())
        fake.put(PAGE, "<html>")
        assertEquals(ConnectProblem.OTHER, problem())
        fake.isOnline = false
        assertEquals(ConnectProblem.OFFLINE, problem())
    }

    @Test
    fun anAnswerFromAnotherHostIsNoAnswer() = runTest {
        val moved = "https://new.example.com/page"
        fake.put(PAGE, "", HttpStatusCode.MovedPermanently, headersOf(HttpHeaders.Location, moved))
        fake.put(moved, "\"hello\"", HttpStatusCode.Unauthorized)
        assertEquals(ConnectProblem.MOVED, problem())
    }

    @Test
    fun aTokenIsCleanedAndNeverShown() = runTest {
        assertEquals("abc", Login(Secret(" abc\n")).cleaned().token.value)
        for (typed in listOf("", "  ", "ab\nc", "abc\u200b")) {
            assertEquals(
                ConnectProblem.WRONG_TOKEN,
                problemOf { Login(Secret(typed)).cleaned() }
            )
        }
        val login = Login(Secret("abc"), "acme", "asha@example.com")
        assertFalse("abc" in "$login ${login.token}")
    }
}
