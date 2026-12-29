package io.github.ezio4518.questline.panel

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat

/**
 * Hears when the user leaves for somewhere else. The panel lies above every app and would stay there.
 *
 * @param onLeave Home, Recents and the like.
 * @param onScreenOff the phone went to sleep, so nothing is drawn any more.
 */
internal class LeaveWatch(
    private val context: Context,
    private val onLeave: () -> Unit,
    private val onScreenOff: () -> Unit
) : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_SCREEN_OFF) onScreenOff() else onLeave()
    }

    @Suppress("DEPRECATION") // Only sending the second one is forbidden.
    fun start() {
        val filter = IntentFilter(Intent.ACTION_SCREEN_OFF)
        filter.addAction(Intent.ACTION_CLOSE_SYSTEM_DIALOGS)
        ContextCompat.registerReceiver(context, this, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    fun stop() = context.unregisterReceiver(this)
}
