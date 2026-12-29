package io.github.ezio4518.questline.system

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TitlesOnPhoneTest {
    @Test
    fun theDownloadCountsInPercent() {
        assertEquals(0, percentOf(loaded = 0, size = 4_000_000_000))
        assertEquals(50, percentOf(loaded = 2_000_000_000, size = 4_000_000_000))
        assertEquals(100, percentOf(loaded = 5_000_000_000, size = 4_000_000_000))
    }

    @Test
    fun withoutASizeNobodyKnowsThePercent() {
        assertNull(percentOf(loaded = 7, size = 0))
    }
}
