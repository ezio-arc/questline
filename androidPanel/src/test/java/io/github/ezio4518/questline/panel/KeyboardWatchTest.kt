package io.github.ezio4518.questline.panel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardWatchTest {
    private var inMetrics = 0
    private var isWaiting = false
    private var changes = 0
    private val watch = KeyboardWatch(
        heightInMetrics = { inMetrics },
        lookLater = { isWaiting = true },
        stopLooking = { isWaiting = false },
        onChange = { changes++ }
    )

    private fun lookAgain() {
        isWaiting = false
        watch.look()
    }

    private fun openKeyboard() {
        inMetrics = 800
        watch.onInsets(isVisible = true)
    }

    @Test
    fun itLooksByItselfOnceTheMetricsShowTheKeyboard() {
        assertTrue(watch.needsInsets)
        openKeyboard()
        assertTrue(watch.isOpen)
        assertFalse(watch.needsInsets)
        assertTrue(isWaiting)
        assertEquals(800, watch.height)
        assertEquals(1, changes)
    }

    @Test
    fun theInsetsSayNothingAnyMoreAfterThat() {
        openKeyboard()
        watch.onInsets(isVisible = false)
        assertTrue(watch.isOpen)
        assertEquals(1, changes)
    }

    @Test
    fun itAsksForTheInsetsAgainAfterTheKeyboardIsGone() {
        openKeyboard()
        inMetrics = 0
        lookAgain()
        assertFalse(watch.isOpen)
        assertTrue(watch.needsInsets)
        assertFalse(isWaiting)
        assertEquals(2, changes)
    }

    @Test
    fun anotherHeightIsAChangeAndTheSameOneIsNone() {
        openKeyboard()
        lookAgain()
        assertEquals(1, changes)
        inMetrics = 500
        lookAgain()
        assertEquals(500, watch.height)
        assertEquals(2, changes)
    }

    @Test
    fun theInsetsStayInChargeWhereTheMetricsSayNothing() {
        watch.onInsets(isVisible = true)
        assertTrue(watch.isOpen)
        assertTrue(watch.needsInsets)
        watch.onInsets(isVisible = false)
        assertFalse(watch.isOpen)
        assertFalse(isWaiting)
        assertEquals(2, changes)
    }

    @Test
    fun itGivesUpWhereTheMetricsNeverSayAnything() {
        watch.onInsets(isVisible = true)
        var looks = 0
        while (isWaiting && looks < 100) {
            lookAgain()
            looks++
        }
        assertFalse(isWaiting)
        assertTrue(looks < 10)
        assertTrue(watch.isOpen)
    }

    @Test
    fun itRestsWhileTheScreenIsOff() {
        openKeyboard()
        watch.pause()
        assertFalse(isWaiting)
        watch.resume()
        assertTrue(isWaiting)
        watch.stop()
        watch.resume()
        assertFalse(isWaiting)
    }
}
