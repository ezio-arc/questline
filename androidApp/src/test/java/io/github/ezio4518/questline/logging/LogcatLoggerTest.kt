@file:Suppress("ForbiddenImport")

package io.github.ezio4518.questline.logging

import android.util.Log
import io.github.ezio4518.questline.core.logging.LogLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LogcatLoggerTest {
    @Test
    fun eachLevelKeepsItsMeaning() {
        assertEquals(
            listOf(Log.DEBUG, Log.INFO, Log.WARN, Log.ERROR),
            LogLevel.entries.map { it.priority }
        )
    }

    @Test
    fun aShortTextStaysInOnePiece() {
        assertEquals(listOf("SAVE_FAILED\n    at Room"), "SAVE_FAILED\n    at Room".inPieces(30))
    }

    @Test
    fun aLongStackIsCutBetweenItsLinesAndLosesNothing() {
        val stack = List(100) { "    at Frame$it" }.joinToString("\n") + "\nCaused by: Disk"

        val pieces = stack.inPieces(longest = 50)

        assertTrue(pieces.all { it.length <= 50 })
        assertEquals(stack, pieces.joinToString("\n"))
    }

    @Test
    fun aLineThatIsTooLongAloneIsCutInside() {
        assertEquals(listOf("abc", "de"), "abcde".inPieces(longest = 3))
    }
}
