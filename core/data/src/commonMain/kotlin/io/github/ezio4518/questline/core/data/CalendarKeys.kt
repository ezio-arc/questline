package io.github.ezio4518.questline.core.data

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import io.github.ezio4518.questline.core.model.AskedEvents
import io.github.ezio4518.questline.core.model.CalendarId
import io.github.ezio4518.questline.core.model.CalendarSettings
import io.github.ezio4518.questline.core.model.EventDay
import io.github.ezio4518.questline.core.model.EventId
import kotlin.time.Instant

internal object CalendarKeys {
    val isOn = booleanPreferencesKey("calendar_is_on")
    val chosen = stringSetPreferencesKey("calendar_chosen")
    val isOffered = booleanPreferencesKey("calendar_is_offered")

    /** The ids are the ones of this device's calendar store. On another one they are other events. */
    val asked = stringSetPreferencesKey("calendar_asked_events")
    val askedDays = stringSetPreferencesKey("calendar_asked_days")
}

internal fun Preferences.toCalendarSettings(): CalendarSettings {
    val default = CalendarSettings()
    return CalendarSettings(
        isOn = this[CalendarKeys.isOn] ?: default.isOn,
        chosen = this[CalendarKeys.chosen]?.map(::CalendarId)?.toSet(),
        isOffered = this[CalendarKeys.isOffered] ?: default.isOffered,
        asked = AskedEvents(
            events = this[CalendarKeys.asked].orEmpty().map(::EventId).toSet(),
            days = this[CalendarKeys.askedDays].orEmpty().mapNotNull(::eventDayOf).toSet()
        )
    )
}

/** The start comes first, because an id can have any character in it. */
private fun EventDay.stored() = "${start.toEpochMilliseconds()} ${event.value}"

private fun eventDayOf(stored: String): EventDay? {
    val start = stored.substringBefore(' ').toLongOrNull()
    val id = stored.substringAfter(' ', missingDelimiterValue = "")
    if (start == null || id.isBlank()) return null
    return EventDay(EventId(id), Instant.fromEpochMilliseconds(start))
}

internal fun MutablePreferences.saveCalendar(settings: CalendarSettings) {
    this[CalendarKeys.isOn] = settings.isOn
    this[CalendarKeys.isOffered] = settings.isOffered
    this[CalendarKeys.asked] = settings.asked.events.map { it.value }.toSet()
    this[CalendarKeys.askedDays] = settings.asked.days.map { it.stored() }.toSet()
    val chosen = settings.chosen
    if (chosen == null) {
        remove(CalendarKeys.chosen)
    } else {
        this[CalendarKeys.chosen] = chosen.map { it.value }.toSet()
    }
}
