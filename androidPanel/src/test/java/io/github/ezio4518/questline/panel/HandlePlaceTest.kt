package io.github.ezio4518.questline.panel

import org.junit.Assert.assertEquals
import org.junit.Test

class HandlePlaceTest {
    @Test
    fun theWholeHandleStaysClearOfTheSystemGestures() {
        assertEquals(150, handleTop(screen = 1000, length = 200, position = 15))
        assertEquals(850 - 200, handleTop(screen = 1000, length = 200, position = 85))
    }

    @Test
    fun eachPlaceOfTheSliderMovesTheHandle() {
        assertEquals(328, handleTop(screen = 1000, length = 200, position = 40))
        val places = (15..85).map { handleTop(screen = 1000, length = 200, position = it) }
        assertEquals(places.distinct(), places)
    }

    @Test
    fun theHandleStaysClearOfTheKeyboard() {
        assertEquals(400, handleTop(screen = 1000, length = 200, position = 85, keyboard = 400))
        assertEquals(328, handleTop(screen = 1000, length = 200, position = 40, keyboard = 400))
        assertEquals(0, handleTop(screen = 1000, length = 200, position = 40, keyboard = 900))
    }

    @Test
    fun withTalkBackTheHandleIsAsWideAsItGets() {
        assertEquals(20, touchWidth(setting = 20, isFoundByTouch = false))
        assertEquals(32, touchWidth(setting = 20, isFoundByTouch = true))
    }

    @Test
    fun aHandleThatIsTooLongStartsAtTheTop() {
        assertEquals(45, handleTop(screen = 300, length = 400, position = 85))
    }
}
