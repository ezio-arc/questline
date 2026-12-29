package io.github.ezio4518.questline.system

import android.os.SystemClock
import kotlin.time.AbstractLongTimeSource
import kotlin.time.DurationUnit

/** Goes on while the phone sleeps, where the clock of `TimeSource.Monotonic` stands still. */
object TimeInSleep : AbstractLongTimeSource(DurationUnit.NANOSECONDS) {
    override fun read(): Long = SystemClock.elapsedRealtimeNanos()
}
