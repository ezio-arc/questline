package io.github.ezio4518.questline.panel

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import io.github.ezio4518.questline.core.words.PanelTexts

private const val CHANNEL = "panel"

/**
 * Android asks for one as long as the service runs. This kind makes no sound. Android doesn't allow
 * a quieter one here.
 */
internal fun Context.panelNotification(onTap: Intent): Notification {
    val channel = NotificationChannel(
        CHANNEL,
        PanelTexts.TITLE,
        NotificationManager.IMPORTANCE_LOW
    )
    getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    return Notification.Builder(this, CHANNEL)
        .setSmallIcon(R.drawable.ic_panel)
        .setContentTitle(PanelTexts.IS_ON)
        .setContentIntent(
            PendingIntent.getActivity(
                this,
                0,
                onTap,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        )
        .setOngoing(true)
        .build()
}
