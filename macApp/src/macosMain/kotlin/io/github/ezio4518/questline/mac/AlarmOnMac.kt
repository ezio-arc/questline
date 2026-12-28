package io.github.ezio4518.questline.mac

import io.github.ezio4518.questline.core.notices.AlarmClock
import kotlin.concurrent.Volatile
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Rings while the app runs. The wait stands still while the Mac sleeps, so [NoticesOnMac] looks
 * again when it wakes up.
 */
internal class AlarmOnMac(
    private val scope: CoroutineScope,
    private val clock: Clock = Clock.System,
    private val ring: suspend () -> Unit
) : AlarmClock {
    @Volatile
    private var waiting: Job? = null

    override fun wakeAt(instant: Instant) {
        waiting?.cancel()
        waiting = scope.launch {
            delay(instant - clock.now())
            // The ring sets the next alarm, which cancels this wait.
            scope.launch { ring() }
        }
    }
}
