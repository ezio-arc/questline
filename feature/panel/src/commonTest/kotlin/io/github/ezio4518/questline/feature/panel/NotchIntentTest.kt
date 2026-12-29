package io.github.ezio4518.questline.feature.panel

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.milliseconds

private val AWAY = Pointer(inNotch = false, inPanel = false)
private val NOTCH = Pointer(inNotch = true, inPanel = true)
private val PANEL = Pointer(inNotch = false, inPanel = true)

class NotchIntentTest {
    private var intent: NotchIntent = NotchIntent.Closed()
    private var isBusy = false

    private fun at(ms: Int, pointer: Pointer): NotchIntent =
        intent.next(pointer, ms.milliseconds, isBusy).also { intent = it }

    @Test
    fun opensForAPointerThatStays() {
        assertIs<NotchIntent.Closed>(at(0, NOTCH))
        assertIs<NotchIntent.Closed>(at(119, NOTCH))
        assertIs<NotchIntent.Open>(at(120, NOTCH))
    }

    @Test
    fun staysClosedForAPointerThatPasses() {
        at(0, NOTCH)
        at(80, AWAY)
        assertIs<NotchIntent.Closed>(at(200, NOTCH))
        assertIs<NotchIntent.Closed>(at(310, NOTCH))
    }

    @Test
    fun staysClosedForAWindowThatIsDraggedToTheTop() {
        at(0, NOTCH.copy(isPressed = true))
        at(500, NOTCH)
        assertIs<NotchIntent.Closed>(at(1_000, NOTCH))
        at(1_100, AWAY)
        at(1_200, NOTCH)
        assertIs<NotchIntent.Open>(at(1_320, NOTCH))
    }

    @Test
    fun closesOnceThePointerIsGone() {
        intent = NotchIntent.Open(wasInside = true)
        at(0, AWAY)
        assertIs<NotchIntent.Open>(at(349, AWAY))
        assertEquals(NotchIntent.Closed(), at(350, AWAY))
    }

    @Test
    fun staysOpenWhenThePointerComesBack() {
        intent = NotchIntent.Open(wasInside = true)
        at(0, AWAY)
        at(300, PANEL)
        at(400, AWAY)
        assertIs<NotchIntent.Open>(at(700, AWAY))
    }

    @Test
    fun staysOpenWhileSomethingIsTyped() {
        intent = NotchIntent.Open(wasInside = true)
        isBusy = true
        at(0, AWAY)
        assertIs<NotchIntent.Open>(at(5_000, AWAY))
        isBusy = false
        at(5_100, AWAY)
        assertIs<NotchIntent.Closed>(at(5_450, AWAY))
    }

    /** The time before the typing doesn't count. */
    @Test
    fun typingStartsTheCountAnew() {
        intent = NotchIntent.Open(wasInside = true)
        at(0, AWAY)
        isBusy = true
        at(200, AWAY)
        isBusy = false
        assertIs<NotchIntent.Open>(at(5_000, AWAY))
        assertIs<NotchIntent.Closed>(at(5_350, AWAY))
    }

    @Test
    fun aPressStartsTheCountAnew() {
        intent = NotchIntent.Open(wasInside = true)
        at(0, AWAY)
        at(200, AWAY.copy(isPressed = true))
        assertIs<NotchIntent.Open>(at(5_000, AWAY))
    }

    @Test
    fun staysOpenWhileATaskIsDraggedOut() {
        intent = NotchIntent.Open(wasInside = true)
        at(0, AWAY.copy(isPressed = true))
        assertIs<NotchIntent.Open>(at(900, AWAY.copy(isPressed = true)))
    }

    @Test
    fun theKeyboardOpensItWithoutThePointer() {
        intent = NotchIntent.Open(wasInside = false)
        at(0, AWAY)
        assertIs<NotchIntent.Open>(at(5_000, AWAY))
        at(5_100, PANEL)
        at(5_200, AWAY)
        assertIs<NotchIntent.Closed>(at(5_550, AWAY))
    }

    @Test
    fun aBlockedNotchWaitsUntilThePointerLeaves() {
        intent = NotchIntent.Closed(isBlocked = true)
        assertIs<NotchIntent.Closed>(at(5_000, NOTCH))
        at(5_100, AWAY)
        at(5_200, NOTCH)
        assertIs<NotchIntent.Open>(at(5_320, NOTCH))
    }

    @Test
    fun asksForAnotherLookOnlyWhileTheClockDecides() {
        assertEquals(null, intent.wait)
        assertEquals(120.milliseconds, at(0, NOTCH).wait)
        assertEquals(null, at(120, NOTCH).wait)
        assertEquals(350.milliseconds, at(200, AWAY).wait)
    }
}
