package io.github.ezio4518.questline.mac

import io.github.ezio4518.questline.core.analytics.AnalyticsTracker
import io.github.ezio4518.questline.core.data.Quests
import io.github.ezio4518.questline.core.data.Surface
import io.github.ezio4518.questline.core.notices.NoticeAction
import io.github.ezio4518.questline.core.notices.NoticeEngine
import io.github.ezio4518.questline.core.rules.Command
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import platform.AppKit.NSWorkspace
import platform.AppKit.NSWorkspaceDidWakeNotification
import platform.Foundation.NSActivityUserInitiatedAllowingIdleSystemSleep
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSSystemClockDidChangeNotification
import platform.Foundation.NSSystemTimeZoneDidChangeNotification
import platform.Foundation.beginActivityWithOptions
import platform.darwin.NSObjectProtocol

private val WITHOUT_A_SCREEN = setOf(NoticeAction.DONE, NoticeAction.PUSH, NoticeAction.SNOOZE)

/** Keeps the reminders on time, and does what the user answers to them. */
internal class NoticesOnMac(
    private val engine: NoticeEngine,
    private val notifier: NotifierOnMac,
    private val quests: Quests,
    private val day: DayOnMac,
    private val analytics: AnalyticsTracker,
    private val scope: CoroutineScope
) {
    /** macOS ends the activity as soon as nobody holds this. */
    private var activity: NSObjectProtocol? = null

    /** @param onOpen gets the answers that need a screen, on the main thread. */
    fun start(onOpen: (NoticeAnswer) -> Unit) {
        // macOS slows down an app that nobody looks at, and reminders would come late.
        activity = NSProcessInfo.processInfo.beginActivityWithOptions(
            NSActivityUserInitiatedAllowingIdleSystemSleep,
            "Reminders"
        )
        notifier.onAnswer = { answer -> if (!follow(answer)) onOpen(answer) }
        scope.launch {
            day.prepare()
            engine.startIn(scope)
        }
        val look = { _: Any? ->
            scope.launch { look() }
            Unit
        }
        NSWorkspace.sharedWorkspace.notificationCenter
            .addObserverForName(NSWorkspaceDidWakeNotification, null, null, look)
        NSNotificationCenter.defaultCenter.run {
            addObserverForName(NSSystemClockDidChangeNotification, null, null, look)
            addObserverForName(NSSystemTimeZoneDidChangeNotification, null, null, look)
        }
    }

    /** To be called when the alarm rings, and after everything that can make it wrong. */
    suspend fun look() {
        day.prepare()
        engine.tick()
    }

    /** @return whether [answer] needs no screen. */
    private fun follow(answer: NoticeAnswer): Boolean {
        if (answer.action == NoticeAction.OPEN) {
            scope.launch { analytics.noticeOpened(answer.kind) }
        }
        val id = answer.task.takeIf { answer.action in WITHOUT_A_SCREEN } ?: return false
        scope.launch {
            // The task can be a Main Quest by now. The button to push it was clear enough.
            when (answer.action) {
                NoticeAction.DONE -> send(Command.Complete(id))
                NoticeAction.PUSH -> send(Command.Push(id, confirmed = true))
                else -> engine.snooze(id)
            }
            engine.tick()
        }
        return true
    }

    private suspend fun send(command: Command) {
        quests.send(command, Surface.NOTIFICATION)
    }
}
