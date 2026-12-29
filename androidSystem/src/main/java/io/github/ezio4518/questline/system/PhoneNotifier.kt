package io.github.ezio4518.questline.system

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import io.github.ezio4518.questline.core.model.NoticeKind
import io.github.ezio4518.questline.core.notices.NoticeAction
import io.github.ezio4518.questline.core.notices.NoticeCard
import io.github.ezio4518.questline.core.notices.Notifier
import io.github.ezio4518.questline.core.rules.Notice
import io.github.ezio4518.questline.core.words.NoticeTexts
import kotlin.time.Clock

/** Every notification of a [Notice] has this id, and the key of the notice as its tag. */
private const val NOTICE_ID = 1
private const val SUMMARY_ID = 2

/** It decides which ones come through while the phone is on "Do not disturb". */
private val NoticeKind.category: String?
    get() = when (this) {
        NoticeKind.REMINDER -> NotificationCompat.CATEGORY_REMINDER
        NoticeKind.EVENT_SOON -> NotificationCompat.CATEGORY_EVENT
        else -> null
    }

class PhoneNotifier(private val context: Context, private val links: NoticeLinks) : Notifier {
    private val manager = context.getSystemService(NotificationManager::class.java)

    override fun show(card: NoticeCard, isSilent: Boolean): Boolean {
        val notice = card.notice
        manager.open(notice.kind, card.kindName)
        if (!mayShow(notice.kind)) return false
        val otherReminders = shown().filterValues { it.isReminder } - notice.key
        manager.notify(notice.key, NOTICE_ID, notification(card, isSilent))
        if (notice is Notice.Reminder && otherReminders.isNotEmpty()) {
            manager.notify(SUMMARY_ID, summary())
        }
        return true
    }

    override fun refresh(card: NoticeCard) {
        val old = shown()[card.notice.key]?.extras ?: return
        val says = listOf(Notification.EXTRA_TITLE, Notification.EXTRA_TEXT)
            .map { old.getCharSequence(it)?.toString() }
        if (says != listOf(card.title, card.text)) {
            manager.notify(card.notice.key, NOTICE_ID, notification(card, isSilent = true))
        }
    }

    override fun hide(notice: Notice) = manager.cancel(notice.key, NOTICE_ID)

    override fun keep(keys: Set<String>) {
        val (stay, go) = shown().toList().partition { (key, _) -> key in keys }
        go.forEach { (key, _) -> manager.cancel(key, NOTICE_ID) }
        if (stay.none { (_, notification) -> notification.isReminder }) manager.cancel(SUMMARY_ID)
    }

    private fun mayShow(kind: NoticeKind): Boolean = manager.areNotificationsEnabled() &&
        manager.getNotificationChannel(kind.channel)?.importance !=
        NotificationManager.IMPORTANCE_NONE

    /** By their keys. The one of the edge panel has no tag, so it is not in here. */
    private fun shown(): Map<String, Notification> = manager.activeNotifications
        .filter { it.id == NOTICE_ID && it.tag != null }
        .associate { it.tag to it.notification }

    private val Notification.isReminder get() = channelId == NoticeKind.REMINDER.channel

    private fun notification(card: NoticeCard, isSilent: Boolean): Notification {
        val notice = card.notice
        return NotificationCompat.Builder(context, notice.kind.channel)
            .setSmallIcon(R.drawable.ic_notice)
            .setContentTitle(card.title)
            .setContentText(card.text)
            .setCategory(notice.kind.category)
            .setGroup(notice.kind.channel)
            .setSilent(isSilent)
            .setAutoCancel(true)
            .setContentIntent(activity(links.to(notice), notice))
            .apply {
                if (notice is Notice.EventSoon) {
                    val left = notice.event.start - Clock.System.now()
                    setTimeoutAfter(left.inWholeMilliseconds.coerceAtLeast(1))
                }
                for ((action, label) in card.buttons) addAction(0, label, onTap(action, notice))
            }
            .build()
    }

    /** The line above a group. Android shows no group without one. It never makes a sound. */
    private fun summary(): Notification =
        NotificationCompat.Builder(context, NoticeKind.REMINDER.channel)
            .setSmallIcon(R.drawable.ic_notice)
            .setContentTitle(NoticeTexts.REMINDERS)
            .setGroup(NoticeKind.REMINDER.channel)
            .setGroupSummary(true)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setAutoCancel(true)
            .build()

    /**
     * Android doesn't let a receiver open a screen, so what needs one goes straight to the app. Only
     * a reminder has buttons that don't.
     */
    private fun onTap(action: NoticeAction, notice: Notice): PendingIntent? {
        val task = (notice as? Notice.Reminder)?.task?.id
        return when {
            task == null || action == NoticeAction.OPEN -> activity(links.to(notice), notice)
            action == NoticeAction.PUSH_IN_APP -> activity(links.toPush(task), notice)
            else -> PendingIntent.getBroadcast(
                context,
                0,
                NoticeButtonReceiver.intent(context, action, task).markedWith(notice),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        }
    }

    private fun activity(intent: Intent, notice: Notice): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        intent.markedWith(notice),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )
}

/**
 * Android takes two intents for the same one when only their extras differ, but not their data. One
 * to the calendar app has data already.
 */
private fun Intent.markedWith(notice: Notice): Intent =
    if (data == null) setData(Uri.fromParts("questline", notice.key, null)) else this
