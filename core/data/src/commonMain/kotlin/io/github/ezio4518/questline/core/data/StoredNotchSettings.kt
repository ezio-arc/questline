package io.github.ezio4518.questline.core.data

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import io.github.ezio4518.questline.core.model.NotchSettings

private object NotchKeys {
    val showsDay = booleanPreferencesKey("notch_shows_day")
    val opensInFullScreen = booleanPreferencesKey("notch_opens_in_full_screen")
}

internal fun Preferences.toNotchSettings(): NotchSettings {
    val default = NotchSettings()
    return NotchSettings(
        showsDay = this[NotchKeys.showsDay] ?: default.showsDay,
        opensInFullScreen = this[NotchKeys.opensInFullScreen] ?: default.opensInFullScreen
    )
}

internal fun MutablePreferences.saveNotch(settings: NotchSettings) {
    this[NotchKeys.showsDay] = settings.showsDay
    this[NotchKeys.opensInFullScreen] = settings.opensInFullScreen
}
