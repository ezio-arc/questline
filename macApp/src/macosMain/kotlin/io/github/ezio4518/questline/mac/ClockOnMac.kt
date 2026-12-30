package io.github.ezio4518.questline.mac

import io.github.ezio4518.questline.core.notices.DeviceClock
import io.github.ezio4518.questline.core.words.ClockStyle
import kotlinx.coroutines.flow.MutableStateFlow
import platform.Foundation.NSCurrentLocaleDidChangeNotification
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSLocale
import platform.Foundation.NSNotificationCenter
import platform.Foundation.currentLocale

/** The hour in the way that a language and the settings of the Mac want it. */
private const val PREFERRED_HOUR = "j"
private const val HOURS_OF_24 = "Hk"

internal class ClockOnMac : DeviceClock {
    override val style = MutableStateFlow(clockStyleOf(NSLocale.currentLocale))

    init {
        NSNotificationCenter.defaultCenter
            .addObserverForName(NSCurrentLocaleDidChangeNotification, null, null) { check() }
    }

    override fun check() {
        style.value = clockStyleOf(NSLocale.currentLocale)
    }
}

internal fun clockStyleOf(locale: NSLocale): ClockStyle {
    val format = NSDateFormatter.dateFormatFromTemplate(PREFERRED_HOUR, 0u, locale).orEmpty()
    return if (format.any { it in HOURS_OF_24 }) ClockStyle.HOURS_24 else ClockStyle.HOURS_12
}
