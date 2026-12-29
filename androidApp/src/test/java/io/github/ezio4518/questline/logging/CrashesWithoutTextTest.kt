package io.github.ezio4518.questline.logging

import java.lang.Thread.UncaughtExceptionHandler
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test

class CrashesWithoutTextTest {
    private val before = Thread.getDefaultUncaughtExceptionHandler()
    private val heardByCrashlytics = mutableListOf<Throwable>()
    private val heardByClarity = mutableListOf<Throwable>()

    @Before
    fun startCrashlytics() = Thread.setDefaultUncaughtExceptionHandler { _, crash ->
        heardByCrashlytics += crash
    }

    @After
    fun putBack() = Thread.setDefaultUncaughtExceptionHandler(before)

    /** Clarity reads the crash and hands it on to the handler that was there before. */
    private fun startClarity() {
        val next: UncaughtExceptionHandler? = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, crash ->
            heardByClarity += crash
            next?.uncaughtException(thread, crash)
        }
    }

    private fun crash(crash: Throwable) = Thread.getDefaultUncaughtExceptionHandler()
        ?.uncaughtException(Thread.currentThread(), crash)

    @Test
    fun aHandlerThatCameLaterGetsNoMessageEither() {
        CrashesWithoutText.putOnTop()
        startClarity()
        CrashesWithoutText.putOnTop()

        crash(IllegalStateException("can't save Submit visa form"))

        assertEquals(listOf("java.lang.IllegalStateException"), heardByClarity.map { it.message })
        assertEquals(heardByClarity, heardByCrashlytics)
    }

    @Test
    fun itIsPutOnTopOnlyOnce() {
        CrashesWithoutText.putOnTop()
        val first = Thread.getDefaultUncaughtExceptionHandler()
        CrashesWithoutText.putOnTop()

        assertSame(first, Thread.getDefaultUncaughtExceptionHandler())
    }

    @Test
    fun aCrashForLackOfMemoryKeepsItsType() {
        CrashesWithoutText.putOnTop()
        val crash = OutOfMemoryError()

        crash(crash)

        assertSame(crash, heardByCrashlytics.single())
    }

    @Test
    fun aCrashThatCanNotBeCopiedIsStillReported() {
        CrashesWithoutText.putOnTop()

        crash(
            object : RuntimeException("Submit visa form") {
                override val cause: Throwable get() = error("Submit visa form")
            }
        )

        assertEquals(listOf("unknown"), heardByCrashlytics.map { it.message })
    }
}
