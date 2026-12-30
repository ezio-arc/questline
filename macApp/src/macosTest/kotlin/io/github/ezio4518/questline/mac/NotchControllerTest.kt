package io.github.ezio4518.questline.mac

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import platform.AppKit.NSApplication

class NotchControllerTest {
    @Test
    fun theFirstDrawingCanAskForALookBeforeTheWindowIsMade() {
        // A window needs it.
        NSApplication.sharedApplication
        val scope = MainScope()
        var looks = 0

        NotchController(
            scope = scope,
            displays = Displays(),
            isAsked = { false },
            isAsking = { false },
            stopAsking = {},
            onLook = {}
        ) { notch, _ ->
            if (looks++ == 0) notch.look()
        }
        scope.cancel()

        assertEquals(1, looks)
    }
}
