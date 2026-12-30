package io.github.ezio4518.questline.system

import android.content.Context
import android.text.format.DateFormat
import io.github.ezio4518.questline.core.notices.DeviceClock
import io.github.ezio4518.questline.core.words.ClockStyle
import kotlinx.coroutines.flow.MutableStateFlow

class ClockOnPhone(private val context: Context) : DeviceClock {
    override val style = MutableStateFlow(read())

    override fun check() {
        style.value = read()
    }

    private fun read() =
        if (DateFormat.is24HourFormat(context)) ClockStyle.HOURS_24 else ClockStyle.HOURS_12
}
