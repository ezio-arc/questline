package io.github.ezio4518.questline.mac

import io.github.ezio4518.questline.core.analytics.Permission
import io.github.ezio4518.questline.core.analytics.PermissionAnswers
import io.github.ezio4518.questline.core.data.NoticeCare
import io.github.ezio4518.questline.core.model.NoticeHealth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import platform.Foundation.NSBundle
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNAuthorizationStatus
import platform.UserNotifications.UNAuthorizationStatusAuthorized
import platform.UserNotifications.UNAuthorizationStatusNotDetermined
import platform.UserNotifications.UNAuthorizationStatusProvisional
import platform.UserNotifications.UNUserNotificationCenter

private const val SETTINGS =
    "x-apple.systempreferences:com.apple.Notifications-Settings.extension?id="

internal class NoticeCareOnMac(
    private val center: UNUserNotificationCenter,
    private val answers: PermissionAnswers
) : NoticeCare {
    private val current = MutableStateFlow(NoticeHealth(isKnown = false))
    override val health: StateFlow<NoticeHealth> = current.asStateFlow()

    override fun check() = look { status ->
        current.value = NoticeHealth(isAllowed = status.isAllowed)
        answers.found(Permission.NOTIFICATIONS, status.isAllowed)
    }

    /** macOS asks the user only once. After that, only its settings are left. */
    override fun openNotificationSettings() = look { status ->
        if (status == UNAuthorizationStatusNotDetermined) {
            ask()
        } else {
            if (!status.isAllowed) answers.asked(Permission.NOTIFICATIONS)
            openOnMac(SETTINGS + NSBundle.mainBundle.bundleIdentifier)
        }
    }

    /** An app on a Mac needs no permission for an alarm. */
    override fun openAlarmSettings() = Unit

    private fun ask() = center.requestAuthorizationWithOptions(
        UNAuthorizationOptionAlert or UNAuthorizationOptionSound
    ) { isGiven, _ ->
        answers.decided(Permission.NOTIFICATIONS, isGiven)
        check()
    }

    private fun look(use: (UNAuthorizationStatus) -> Unit) =
        center.getNotificationSettingsWithCompletionHandler { settings ->
            settings?.let { use(it.authorizationStatus) }
        }
}

private val UNAuthorizationStatus.isAllowed: Boolean
    get() = this == UNAuthorizationStatusAuthorized || this == UNAuthorizationStatusProvisional
