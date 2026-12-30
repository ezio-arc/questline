package io.github.ezio4518.questline.feature.panel

import io.github.ezio4518.questline.core.model.PanelSide
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val WIDTH = 400f

class PanelSwipeTest {
    private val left = PanelSwipe(PanelSide.LEFT, WIDTH, density = 1f)
    private val right = PanelSwipe(PanelSide.RIGHT, WIDTH, density = 1f)

    @Test
    fun thePanelFollowsTheFingerToItsOwnSide() {
        assertEquals(0.75f, right.opennessAfter(toTheRight = 100f, openness = 1f))
        assertEquals(0.75f, left.opennessAfter(toTheRight = -100f, openness = 1f))
        assertEquals(1f, right.opennessAfter(toTheRight = -100f, openness = 0.75f))
    }

    @Test
    fun aThrowToTheEdgeClosesIt() {
        assertTrue(right.closesAt(openness = 0.99f, speedToTheRight = 401f))
        assertTrue(left.closesAt(openness = 0.99f, speedToTheRight = -401f))
        assertFalse(right.closesAt(openness = 0.99f, speedToTheRight = -401f))
        assertFalse(left.closesAt(openness = 0.99f, speedToTheRight = 401f))
    }

    @Test
    fun aSlowSwipeClosesItAfterSomeWay() {
        assertFalse(right.closesAt(openness = 1 - 23 / WIDTH, speedToTheRight = 0f))
        assertTrue(right.closesAt(openness = 1 - 25 / WIDTH, speedToTheRight = 0f))
        assertTrue(left.closesAt(openness = 1 - 25 / WIDTH, speedToTheRight = 0f))
    }

    @Test
    fun aThrowBackKeepsItOpen() {
        assertFalse(right.closesAt(openness = 0.5f, speedToTheRight = -401f))
        assertFalse(left.closesAt(openness = 0.5f, speedToTheRight = 401f))
    }

    @Test
    fun largerPixelsNeedALongerWay() {
        val sharp = PanelSwipe(PanelSide.RIGHT, WIDTH, density = 2f)
        assertFalse(sharp.closesAt(openness = 1 - 25 / WIDTH, speedToTheRight = 0f))
    }
}
