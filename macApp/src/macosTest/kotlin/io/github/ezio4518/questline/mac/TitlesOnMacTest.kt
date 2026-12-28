package io.github.ezio4518.questline.mac

import io.github.ezio4518.questline.core.rules.MAX_READ_BY_MODEL
import kotlin.test.Test
import kotlin.test.assertEquals

class TitlesOnMacTest {
    /** `cat` answers with what it was asked. */
    @Test
    fun theProgramGetsTheWholeMessage() {
        val longest = "ज़".repeat(MAX_READ_BY_MODEL).take(MAX_READ_BY_MODEL)
        assertEquals(longest, ask("/bin/cat", longest))
    }

    @Test
    fun aProgramThatDoesNotListenIsNoAnswer() = assertEquals("", ask("/usr/bin/true", "Hi"))
}
