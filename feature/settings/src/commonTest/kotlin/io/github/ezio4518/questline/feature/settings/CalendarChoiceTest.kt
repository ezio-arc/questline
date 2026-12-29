package io.github.ezio4518.questline.feature.settings

import io.github.ezio4518.questline.core.data.CalendarState
import io.github.ezio4518.questline.core.model.CalendarId
import io.github.ezio4518.questline.core.model.CalendarInfo
import io.github.ezio4518.questline.core.model.CalendarSettings
import io.github.ezio4518.questline.core.model.CalendarSnapshot
import kotlin.test.Test
import kotlin.test.assertEquals

class CalendarChoiceTest {
    private val own = CalendarId("own")
    private val family = CalendarId("family")
    private val work = CalendarId("work")
    private val onScreen = CalendarState(
        snapshot = CalendarSnapshot.Connected(emptyList()),
        calendars = listOf(own, family, work).map { CalendarInfo(it, it.value, "me", false) },
        chosen = setOf(own)
    )
    private val settings = CalendarSettings(isOn = true)

    @Test
    fun twoQuickTapsBothCount() {
        val both = settings.turn(family, isOn = true, onScreen).turn(work, isOn = true, onScreen)
        assertEquals(setOf(own, family, work), both.chosen)
    }

    @Test
    fun withoutTheLastCalendarThereIsNone() {
        val none = settings.turn(own, isOn = false, onScreen)
        assertEquals(false, none.isOn)
        assertEquals(null, none.chosen)
    }

    @Test
    fun aCalendarThatThePhoneNoLongerHasDoesNotCount() {
        val old = settings.copy(chosen = setOf(CalendarId("gone"), family))
        assertEquals(setOf(family, work), old.turn(work, isOn = true, onScreen).chosen)
        assertEquals(false, old.turn(family, isOn = false, onScreen).isOn)
    }
}
