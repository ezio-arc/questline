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
import io.github.ezio4518.questline.core.rules.Notice
import kotlin.concurrent.Volatile
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotification
import platform.UserNotifications.UNNotificationAction
import platform.UserNotifications.UNNotificationActionOptionForeground
import platform.UserNotifications.UNNotificationActionOptionNone
import platform.UserNotifications.UNNotificationCategory
import platform.UserNotifications.UNNotificationCategoryOptionNone
import platform.UserNotifications.UNNotificationDefaultActionIdentifier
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

/** The notifications of macOS. */
internal class NotifierOnMac(
    private val center: UNUserNotificationCenter,
    private val logger: Logger,
    private val scope: CoroutineScope
) : Notifier {
    /** Called on the main thread. */
    var onAnswer: (NoticeAnswer) -> Unit = {}

    /** macOS answers later, and by then more can be wanted. */
    @Volatile
    private var wanted = emptySet<String>()

    /** By their ids, which are their buttons. macOS has to know all that are in use. */
    @Volatile
    private var categories = emptyMap<String, UNNotificationCategory>()

    // The center itself holds it only weakly.
    private val answers = Answers()

    init {
        center.delegate = answers
    }

    override fun show(card: NoticeCard, isSilent: Boolean) {
        val notice = card.notice
        val content = UNMutableNotificationContent().apply {
            setTitle(card.title)
            setBody(card.text)
            setThreadIdentifier(notice.kind.name)
            setCategoryIdentifier(categoryOf(card.buttons))
            setUserInfo(notice.facts())
            if (!isSilent) setSound(UNNotificationSound.defaultSound)
        }
        val request = UNNotificationRequest.requestWithIdentifier(notice.key, content, null)
        center.addNotificationRequest(request) { problem ->
            if (problem != null) logger.warn(NotifierEvent.NOTICE_NOT_SHOWN)
        }
        if (notice is Notice.EventSoon) {
            scope.launch {
                // From its start on, "in 10" would be wrong.
                delay(notice.minutes.minutes)
                hide(notice)
            }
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

    private fun categoryOf(buttons: List<NoticeButton>): String {
        val id = buttons.joinToString { "${it.action} ${it.label}" }
        if (id !in categories) {
            val made = UNNotificationCategory.categoryWithIdentifier(
                identifier = id,
                actions = buttons.map { it.toAction() },
                intentIdentifiers = emptyList<String>(),
                options = UNNotificationCategoryOptionNone
            )
            categories += id to made
            center.setNotificationCategories(categories.values.toSet())
        }
        return id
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
            UNNotificationPresentationOptionBanner or
                UNNotificationPresentationOptionList or
                UNNotificationPresentationOptionSound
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

private fun NoticeButton.toAction(): UNNotificationAction {
    val opensApp = action == NoticeAction.PUSH_IN_APP || action == NoticeAction.OPEN
    return UNNotificationAction.actionWithIdentifier(
        identifier = action.name,
        title = label,
        options = if (opensApp) {
            UNNotificationActionOptionForeground
        } else {
            UNNotificationActionOptionNone
        }
    )
}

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
