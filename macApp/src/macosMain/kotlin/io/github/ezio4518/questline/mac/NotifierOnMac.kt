package io.github.ezio4518.questline.mac

import io.github.ezio4518.questline.core.logging.Logger
import io.github.ezio4518.questline.core.logging.warn
import io.github.ezio4518.questline.core.model.EventId
import io.github.ezio4518.questline.core.model.EventLink
import io.github.ezio4518.questline.core.model.NoticeKind
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.notices.NoticeAction
import io.github.ezio4518.questline.core.notices.NoticeButton
import io.github.ezio4518.questline.core.notices.NoticeCard
import io.github.ezio4518.questline.core.notices.Notifier
import io.github.ezio4518.questline.core.notices.noticeButtonSets
import io.github.ezio4518.questline.core.rules.Notice
import kotlin.concurrent.Volatile
import kotlin.time.Instant
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotification
import platform.UserNotifications.UNNotificationAction
import platform.UserNotifications.UNNotificationActionOptionForeground
import platform.UserNotifications.UNNotificationActionOptionNone
import platform.UserNotifications.UNNotificationCategory
import platform.UserNotifications.UNNotificationCategoryOptionNone
import platform.UserNotifications.UNNotificationContent
import platform.UserNotifications.UNNotificationDefaultActionIdentifier
import platform.UserNotifications.UNNotificationInterruptionLevel
import platform.UserNotifications.UNNotificationPresentationOptionBanner
import platform.UserNotifications.UNNotificationPresentationOptionList
import platform.UserNotifications.UNNotificationPresentationOptionSound
import platform.UserNotifications.UNNotificationPresentationOptions
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationResponse
import platform.UserNotifications.UNNotificationSound
import platform.UserNotifications.UNUserNotificationCenter
import platform.UserNotifications.UNUserNotificationCenterDelegateProtocol
import platform.darwin.NSObject

private const val KIND = "kind"
private const val TASK = "task"
private const val EVENT = "event"
private const val START = "start"
private const val END = "end"

private enum class NotifierEvent { NOTICE_NOT_SHOWN }

/** What the user did with a notification. */
internal data class NoticeAnswer(
    val kind: NoticeKind,
    val action: NoticeAction,
    val task: TaskId?,
    val event: EventLink?
)

/**
 * The notifications of macOS.
 *
 * @param isAllowed macOS itself answers this only later.
 */
internal class NotifierOnMac(
    private val center: UNUserNotificationCenter,
    private val logger: Logger,
    private val isAllowed: () -> Boolean
) : Notifier {
    /** Called on the main thread. */
    var onAnswer: (NoticeAnswer) -> Unit = {}

    /** macOS answers later, and by then more can be wanted. */
    @Volatile
    private var wanted = emptySet<String>()

    // The center itself holds it only weakly.
    private val answers = Answers()

    init {
        center.delegate = answers
        // Once and all of them. Each call replaces the ones before, and a notification from before
        // the last start would lose its buttons.
        center.setNotificationCategories(noticeButtonSets.map { it.toCategory() }.toSet())
    }

    override fun show(card: NoticeCard, isSilent: Boolean): Boolean {
        if (!isAllowed()) return false
        send(
            card.toContent().apply {
                if (!isSilent) setSound(UNNotificationSound.defaultSound)
            },
            card
        )
        return true
    }

    override fun refresh(card: NoticeCard) =
        center.getDeliveredNotificationsWithCompletionHandler { shown ->
            val old = shown.orEmpty().filterIsInstance<UNNotification>().map { it.request }
                .find { it.identifier == card.notice.key }?.content
            val isNew = old != null && (old.title != card.title || old.body != card.text)
            if (isNew && card.notice.key in wanted) {
                val passive = UNNotificationInterruptionLevel.UNNotificationInterruptionLevelPassive
                send(card.toContent().apply { setInterruptionLevel(passive) }, card)
            }
        }

    private fun send(content: UNNotificationContent, card: NoticeCard) {
        val request =
            UNNotificationRequest.requestWithIdentifier(card.notice.key, content, null)
        center.addNotificationRequest(request) { problem ->
            if (problem != null) logger.warn(NotifierEvent.NOTICE_NOT_SHOWN)
        }
    }

    override fun hide(notice: Notice) =
        center.removeDeliveredNotificationsWithIdentifiers(listOf(notice.key))

    override fun keep(keys: Set<String>) {
        wanted = keys
        center.getDeliveredNotificationsWithCompletionHandler { shown ->
            val old = shown.orEmpty().filterIsInstance<UNNotification>()
                .map { it.request.identifier } - wanted
            center.removeDeliveredNotificationsWithIdentifiers(old)
        }
    }

    private inner class Answers :
        NSObject(),
        UNUserNotificationCenterDelegateProtocol {
        /** Without this, macOS shows nothing while one of our windows is in front. */
        override fun userNotificationCenter(
            center: UNUserNotificationCenter,
            willPresentNotification: UNNotification,
            withCompletionHandler: (UNNotificationPresentationOptions) -> Unit
        ) = withCompletionHandler(
            when (willPresentNotification.request.content.interruptionLevel) {
                UNNotificationInterruptionLevel.UNNotificationInterruptionLevelPassive ->
                    UNNotificationPresentationOptionList

                else ->
                    UNNotificationPresentationOptionBanner or
                        UNNotificationPresentationOptionList or
                        UNNotificationPresentationOptionSound
            }
        )

        override fun userNotificationCenter(
            center: UNUserNotificationCenter,
            didReceiveNotificationResponse: UNNotificationResponse,
            withCompletionHandler: () -> Unit
        ) {
            didReceiveNotificationResponse.toAnswer()?.let(onAnswer)
            withCompletionHandler()
        }
    }
}

private fun NoticeCard.toContent() = UNMutableNotificationContent().also {
    it.setTitle(title)
    it.setBody(text)
    it.setThreadIdentifier(notice.kind.name)
    it.setCategoryIdentifier(buttons.categoryId)
    it.setUserInfo(notice.facts())
}

private val List<NoticeButton>.categoryId get() = joinToString { "${it.action} ${it.label}" }

private fun List<NoticeButton>.toCategory() = UNNotificationCategory.categoryWithIdentifier(
    identifier = categoryId,
    actions = map { it.toAction() },
    intentIdentifiers = emptyList<String>(),
    options = UNNotificationCategoryOptionNone
)

private fun NoticeButton.toAction() = UNNotificationAction.actionWithIdentifier(
    identifier = action.name,
    title = label,
    options = if (action.opensApp) {
        UNNotificationActionOptionForeground
    } else {
        UNNotificationActionOptionNone
    }
)

/** All that [toAnswer] needs, because the app can have restarted by then. */
internal fun Notice.facts(): Map<Any?, String> = buildMap {
    put(KIND, kind.name)
    if (this@facts is Notice.Reminder) put(TASK, task.id.value)
    if (this@facts is Notice.EventSoon) {
        put(EVENT, event.id.value)
        put(START, event.start.toString())
        put(END, event.end.toString())
    }
}

private fun UNNotificationResponse.toAnswer(): NoticeAnswer? {
    val action = if (actionIdentifier == UNNotificationDefaultActionIdentifier) {
        NoticeAction.OPEN
    } else {
        NoticeAction.entries.find { it.name == actionIdentifier }
    }
    return action?.let { noticeAnswer(it, notification.request.content.userInfo) }
}

/** Null for a notification of another version of the app, which this one doesn't know. */
internal fun noticeAnswer(action: NoticeAction, facts: Map<Any?, *>): NoticeAnswer? {
    val kind = NoticeKind.entries.find { it.name == facts[KIND] } ?: return null
    val start = (facts[START] as? String)?.let(Instant::parseOrNull)
    val end = (facts[END] as? String)?.let(Instant::parseOrNull)
    val event = (facts[EVENT] as? String)?.let(::EventId)
    return NoticeAnswer(
        kind = kind,
        action = action,
        task = (facts[TASK] as? String)?.let(::TaskId),
        event = if (event == null || start == null || end == null) {
            null
        } else {
            EventLink(event, start, end)
        }
    )
}
