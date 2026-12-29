package io.github.ezio4518.questline.mac

import io.github.ezio4518.questline.core.data.Backup
import io.github.ezio4518.questline.core.data.Connections
import io.github.ezio4518.questline.core.data.OwnChanges
import io.github.ezio4518.questline.core.data.Quests
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import platform.AppKit.NSWorkspace
import platform.AppKit.NSWorkspaceDidWakeNotification

private val EVERY = 5.minutes

/** The notch can show the list at any moment, so it has to be right before anybody looks. */
private val CATCHES_UP_EVERY = 15.seconds

/** The app runs all the time, so it needs no work in the background as on the phone. */
internal class SyncOnMac(
    private val backup: Backup,
    private val connections: Connections,
    private val changes: OwnChanges,
    private val quests: Quests,
    private val scope: CoroutineScope
) {
    fun start() {
        scope.launch {
            backup.syncBeforeTheDay()
            quests.keepDayOpen()
        }
        scope.launch { changes.follow { backup.sync() } }
        scope.launch { backup.follow(CATCHES_UP_EVERY) }
        scope.launch { connections.follow() }
        scope.launch {
            while (true) {
                delay(EVERY)
                backup.sync()
            }
        }
        NSWorkspace.sharedWorkspace.notificationCenter.addObserverForName(
            NSWorkspaceDidWakeNotification,
            null,
            null
        ) { _ -> scope.launch { backup.sync() } }
    }

    /** The user looks at the list now. */
    fun refresh() {
        scope.launch { backup.catchUp() }
        scope.launch { connections.refresh() }
    }
}
