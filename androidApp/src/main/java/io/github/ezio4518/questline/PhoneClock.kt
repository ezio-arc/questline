package io.github.ezio4518.questline

import android.os.SystemClock
import kotlin.time.AbstractLongTimeSource
import kotlin.time.DurationUnit

/** Goes on while the phone sleeps. Kotlin's own one stops then, so an hour could take all night. */
internal object PhoneClock : AbstractLongTimeSource(DurationUnit.NANOSECONDS) {
    override fun read(): Long = SystemClock.elapsedRealtimeNanos()
}
