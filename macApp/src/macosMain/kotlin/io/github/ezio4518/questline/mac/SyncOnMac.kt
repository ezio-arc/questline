package io.github.ezio4518.questline.mac

import io.github.ezio4518.questline.core.data.Backup
import io.github.ezio4518.questline.core.data.Connections
import io.github.ezio4518.questline.core.data.OwnChanges
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import platform.AppKit.NSWorkspace
import platform.AppKit.NSWorkspaceDidWakeNotification

/** For the notices, and for an own change that didn't go out, also while the display is off. */
private val SYNCS_EVERY = 5.minutes

/** The notch can show the list at any moment, so it has to be right before anybody looks. */
private val CATCHES_UP_EVERY = 15.seconds

/** The app runs all the time, so it needs no work in the background as on the phone. */
internal class SyncOnMac(
    private val backup: Backup,
    private val connections: Connections,
    private val changes: OwnChanges,
    private val scope: CoroutineScope
) {
    fun start() {
        scope.launch { changes.follow { backup.sync() } }
        WhileDisplayIsOn(scope) { backup.follow(CATCHES_UP_EVERY) }.start()
        scope.launch { connections.follow() }
        scope.launch {
            while (true) {
                delay(SYNCS_EVERY)
                backup.sync()
            }
        }
        NSWorkspace.sharedWorkspace.notificationCenter.addObserverForName(
            NSWorkspaceDidWakeNotification,
            null,
            null
        ) { _ ->
            scope.launch { backup.sync() }
            scope.launch { connections.refresh() }
        }
    }

    /** The user looks at the list now. */
    fun refresh() {
        scope.launch { backup.catchUp() }
        scope.launch { connections.refresh() }
    }
}
