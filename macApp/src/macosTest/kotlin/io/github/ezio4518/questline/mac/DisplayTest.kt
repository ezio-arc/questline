package io.github.ezio4518.questline.mac

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val DOCK = 20

/** A MacBook with an external display to its right. */
class DisplayTest {
    private val macBook = Display(
        area = Area(0.0, 0.0, 1512.0, 982.0),
        notch = Area(663.0, 950.0, 185.0, 32.0),
        menuBar = 33.0
    )
    private val external =
        Display(Area(1512.0, 0.0, 1920.0, 1080.0), notch = null, menuBar = 25.0)

    @Test
    fun thePanelHangsFromTheNotch() {
        val panel = macBook.panel(720.0, 372.0)
        assertEquals(Area(396.0, 610.0, 720.0, 372.0), panel)
    }

    @Test
    fun withoutANotchItIsBelowTheMenuBar() {
        val panel = external.panel(720.0, 372.0)
        assertEquals(1080.0 - 25 - 8, panel.top)
        assertEquals(external.area.middle, panel.middle)
    }

    @Test
    fun aPointerAtTheVeryTopIsStillInside() {
        assertTrue(macBook.area.contains(750.0, 982.0))
    }

    @Test
    fun aMaximizedWindowIsNotFullScreen() {
        val windows = listOf(
            OtherWindow(DOCK, macBook.area),
            OtherWindow(0, Area(0.0, 0.0, 1512.0, 949.0))
        )
        assertFalse(macBook.isFullScreen(windows))
    }

    @Test
    fun anAppInFullScreenHasNoDock() {
        val windows = listOf(OtherWindow(0, Area(0.0, 0.0, 1512.0, 949.0)))
        assertTrue(macBook.isFullScreen(windows))
    }

    @Test
    fun twoAppsInSplitViewAreFullScreenToo() {
        val windows = listOf(
            OtherWindow(0, Area(0.0, 0.0, 752.0, 949.0)),
            OtherWindow(0, Area(760.0, 0.0, 752.0, 949.0))
        )
        assertTrue(macBook.isFullScreen(windows))
        assertFalse(macBook.isFullScreen(windows + OtherWindow(DOCK, macBook.area)))
    }

    @Test
    fun aWindowOnADisplayAboveTheMacBookIsAboveIt() {
        val fromTheTop = Area(0.0, -1080.0, 1920.0, 1080.0)
        assertEquals(
            Area(0.0, 982.0, 1920.0, 1080.0),
            fromTheTop.turnedOver(mainHeight = macBook.area.height)
        )
    }

    @Test
    fun aWindowUnderTheMenuBarEndsThere() {
        val area = Area(0.0, 33.0, 1512.0, 949.0).turnedOver(mainHeight = macBook.area.height)
        assertEquals(macBook.area.top - macBook.menuBar, area.top)
        assertEquals(0.0, area.y)
    }

    @Test
    fun anAppInFullScreenOnTheOtherDisplayDoesNotCount() {
        val windows = listOf(
            OtherWindow(DOCK, macBook.area),
            OtherWindow(0, external.area)
        )
        assertFalse(macBook.isFullScreen(windows))
        assertTrue(external.isFullScreen(windows))
    }
}
