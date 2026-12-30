package io.github.ezio4518.questline.panel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HandlePullTest {
    private val pull = HandlePull(slop = 8f, commit = 24f, panelWidth = 300f, fast = 400f)

    @Test
    fun aTouchDoesNothing() {
        assertNull(pull.opennessAt(5f, along = 0f))
        assertNull(pull.opensAt(5f, inwardSpeed = 0f))
    }

    @Test
    fun thePanelFollowsTheFingerBothWays() {
        assertEquals(0.5f, pull.opennessAt(150f, along = 0f))
        assertEquals(0.01f, pull.opennessAt(3f, along = 0f))
    }

    @Test
    fun itOpensFromTheCommitLengthOn() {
        pull.opennessAt(24f, along = 0f)
        assertEquals(true, pull.opensAt(24f, inwardSpeed = 0f))
        assertEquals(false, pull.opensAt(23f, inwardSpeed = 0f))
    }

    @Test
    fun aThrowBackToTheEdgeClosesIt() {
        pull.opennessAt(200f, along = 0f)
        assertEquals(false, pull.opensAt(200f, inwardSpeed = -900f))
        assertEquals(true, pull.opensAt(200f, inwardSpeed = -100f))
    }

    @Test
    fun aScrollAlongTheEdgeOpensNothing() {
        assertNull(pull.opennessAt(2f, along = -40f))
        assertNull(pull.opennessAt(30f, along = -300f))
        assertNull(pull.opennessAt(200f, along = -300f))
        assertNull(pull.opensAt(200f, inwardSpeed = 900f))
    }

    @Test
    fun aPullStaysOneWhenTheFingerWandersOff() {
        pull.opennessAt(30f, along = 10f)
        assertEquals(0.2f, pull.opennessAt(60f, along = 200f))
    }
}
