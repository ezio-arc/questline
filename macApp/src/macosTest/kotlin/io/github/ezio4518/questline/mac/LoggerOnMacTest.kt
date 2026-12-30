package io.github.ezio4518.questline.mac

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LoggerOnMacTest {
    @Test
    fun keepsTheTypesAndTheStackButNoMessage() {
        val inner = IllegalArgumentException("bad row: Submit visa form")
        val outer = IllegalStateException("can't save Submit visa form", inner)

        val stack = outer.stackWithoutMessages()

        assertTrue(stack.startsWith("kotlin.IllegalStateException\n    at "))
        assertContains(stack, "Caused by: kotlin.IllegalArgumentException\n    at ")
        assertContains(stack, "LoggerOnMacTest")
        assertFalse("visa" in stack)
    }
}
