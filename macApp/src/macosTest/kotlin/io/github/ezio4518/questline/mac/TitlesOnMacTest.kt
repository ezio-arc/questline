package io.github.ezio4518.questline.mac

import io.github.ezio4518.questline.core.rules.MAX_READ_BY_MODEL
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/** Does what the message says. */
private const val SHELL = "/bin/sh"

class TitlesOnMacTest {
    private fun asked(program: String, message: String) = runBlocking { ask(program, message) }

    /** `cat` answers with what it was asked. */
    @Test
    fun theProgramGetsTheWholeMessage() {
        val longest = "ज़".repeat(MAX_READ_BY_MODEL).take(MAX_READ_BY_MODEL)
        assertEquals(longest, asked("/bin/cat", longest).title)
        assertNull(asked("/bin/cat", "Hi").reason)
    }

    @Test
    fun aProgramThatDoesNotListenIsNoAnswer() {
        val answer = asked("/usr/bin/true", "Hi")
        assertNull(answer.title)
        assertEquals(NoTitle.UNKNOWN, answer.reason)
    }

    @Test
    fun aProgramThatCanNotStartIsNoAnswer() {
        assertEquals(NoTitle.NOT_STARTED, asked("/no/such/program", "Hi").reason)
        assertEquals(NoTitle.NOT_STARTED, asked("/etc/hosts", "Hi").reason)
    }

    @Test
    fun theExitCodeSaysWhy() {
        assertEquals(NoTitle.REFUSED, asked(SHELL, "exit 16").reason)
        assertEquals(NoTitle.STOPPED, asked(SHELL, "kill -ALRM $$").reason)
    }

    @Test
    fun theProgramEndsWhenNobodyWaits() {
        val start = TimeSource.Monotonic.markNow()
        val answer = runBlocking {
            withTimeoutOrNull(200.milliseconds) { ask(SHELL, "exec sleep 20") }
        }
        assertNull(answer)
        assertTrue(start.elapsedNow() < 10.seconds)
    }
}
