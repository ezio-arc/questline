package io.github.ezio4518.questline.mac

import io.github.ezio4518.questline.core.data.Backup
import io.github.ezio4518.questline.core.data.OwnChanges
import io.github.ezio4518.questline.core.data.Quests
import kotlin.concurrent.Volatile
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import platform.AppKit.NSWorkspace
import platform.AppKit.NSWorkspaceDidWakeNotification

private val EVERY = 5.minutes

/** A look at the list right after another one brings nothing new. */
private val FRESH = 1.minutes

/** The app runs all the time, so it needs no work in the background as on the phone. */
internal class SyncOnMac(
    private val backup: Backup,
    private val changes: OwnChanges,
    private val quests: Quests,
    private val scope: CoroutineScope
) {
    @Volatile
    private var last: TimeSource.Monotonic.ValueTimeMark? = null

    fun start() {
        scope.launch {
            backup.syncBeforeTheDay()
            quests.keepDayOpen()
        }
        scope.launch { changes.follow { sync() } }
        scope.launch {
            while (true) {
                delay(EVERY)
                sync()
            }
        }
        NSWorkspace.sharedWorkspace.notificationCenter.addObserverForName(
            NSWorkspaceDidWakeNotification,
            null,
            null
        ) { _ -> scope.launch { sync() } }
    }

    /** The user looks at the list now. */
    fun refresh() {
        if (last?.elapsedNow().let { it == null || it > FRESH }) scope.launch { sync() }
    }

    private suspend fun sync() {
        last = TimeSource.Monotonic.markNow()
        backup.sync()
    }
}
