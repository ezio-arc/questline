package io.github.ezio4518.questline.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.notices.DeviceClock
import io.github.ezio4518.questline.core.notices.NoticeAction
import io.github.ezio4518.questline.core.notices.NoticeEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/** The alarm rings, or Android forgot it. A new time format comes as a new time. */
class AlarmReceiver :
    BroadcastReceiver(),
    KoinComponent {
    private val clock: DeviceClock by inject()
    private val engine: NoticeEngine by inject()
    private val scope: CoroutineScope by inject()

    override fun onReceive(context: Context, intent: Intent) {
        clock.check()
        finishIn(scope) { engine.tick() }
    }
}

/** A button on a notification, for all that needs no screen. */
class NoticeButtonReceiver :
    BroadcastReceiver(),
    KoinComponent {
    private val engine: NoticeEngine by inject()
    private val scope: CoroutineScope by inject()

    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.taskId ?: return
        val action = NoticeAction.entries.find { it.name == intent.action } ?: return
        finishIn(scope) { engine.answer(action, id) }
    }

    companion object {
        private const val TASK = "task"

        private val Intent.taskId: TaskId? get() = getStringExtra(TASK)?.let(::TaskId)

        internal fun intent(context: Context, action: NoticeAction, task: TaskId): Intent =
            Intent(context, NoticeButtonReceiver::class.java)
                .setAction(action.name)
                .putExtra(TASK, task.value)
    }
}

/** Android may end the app right after `onReceive`, unless it is told to wait. */
private fun BroadcastReceiver.finishIn(scope: CoroutineScope, work: suspend () -> Unit) {
    val pending = goAsync()
    scope.launch {
        try {
            work()
        } finally {
            pending.finish()
        }
    }
}
