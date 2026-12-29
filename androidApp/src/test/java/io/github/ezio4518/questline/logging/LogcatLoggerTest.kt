@file:Suppress("ForbiddenImport")

package io.github.ezio4518.questline.logging

import android.util.Log
import io.github.ezio4518.questline.core.logging.LogLevel
import org.junit.Assert.assertEquals
import org.junit.Test

class LogcatLoggerTest {
    @Test
    fun eachLevelKeepsItsMeaning() {
        assertEquals(
            listOf(Log.DEBUG, Log.INFO, Log.WARN, Log.ERROR),
            LogLevel.entries.map { it.priority }
        )
    }
}
