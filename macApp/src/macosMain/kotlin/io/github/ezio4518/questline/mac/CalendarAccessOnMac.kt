@file:OptIn(ExperimentalForeignApi::class)

package io.github.ezio4518.questline.mac

import io.github.ezio4518.questline.core.analytics.Permission
import io.github.ezio4518.questline.core.analytics.PermissionAnswers
import io.github.ezio4518.questline.core.data.CalendarFeed
import io.github.ezio4518.questline.core.data.SettingsRepository
import io.github.ezio4518.questline.core.model.CalendarProblem
import io.github.ezio4518.questline.core.model.CalendarSettings
import io.github.ezio4518.questline.core.model.EventDay
import io.github.ezio4518.questline.core.model.EventLink
import io.github.ezio4518.questline.feature.shell.CalendarActions
import kotlin.time.Instant
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.format.char
import kotlinx.datetime.toLocalDateTime
import platform.EventKit.EKAuthorizationStatusNotDetermined
import platform.EventKit.EKEntityType
import platform.EventKit.EKEventStore
import platform.Foundation.NSError
import platform.Foundation.NSSelectorFromString

private const val PRIVACY =
    "x-apple.systempreferences:com.apple.preference.security?Privacy_Calendars"
private const val ACCOUNTS =
    "x-apple.systempreferences:com.apple.Internet-Accounts-Settings.extension"
private const val CALENDAR_APP = "ical://"

/** Asks for the calendar, and leads to the places of macOS that belong to it. */
internal class CalendarAccessOnMac(
    private val store: EKEventStore,
    private val feed: CalendarFeed,
    private val settings: SettingsRepository,
    private val answers: PermissionAnswers,
    private val scope: CoroutineScope
) : CalendarActions {
    private var waitsForPermission = false

    override fun connect() {
        val status = EKEventStore.authorizationStatusForEntityType(EKEntityType.EKEntityTypeEvent)
        when {
            mayReadCalendar() -> turnOn()

            status == EKAuthorizationStatusNotDetermined -> ask()

            // macOS asks the user only once. After that, only its settings are left.
            else -> {
                waitsForPermission = true
                answers.asked(Permission.CALENDAR)
                openOnMac(PRIVACY)
            }
        }
    }

    override fun fix(problem: CalendarProblem) = when (problem) {
        CalendarProblem.NOT_ALLOWED -> connect()
        CalendarProblem.NO_CALENDAR -> openOnMac(ACCOUNTS)
    }

    override fun open(event: EventLink) {
        val item = store.eventWithIdentifier(event.id.value)
        openOnMac(
            item?.let {
                eventAddress(it.calendarItemIdentifier, event.start, it.hasRecurrenceRules)
            }
                ?: CALENDAR_APP
        )
    }

    override fun answered(day: EventDay, asksNextTime: Boolean) =
        change { it.copy(asked = it.asked.with(day, asksNextTime)) }

    override fun askAgain(day: EventDay) = change { it.copy(asked = it.asked.without(day)) }

    /** To be called on every return to the app. */
    fun check() {
        val isAllowed = mayReadCalendar()
        answers.found(Permission.CALENDAR, isAllowed)
        if (waitsForPermission && isAllowed) turnOn() else feed.check()
    }

    private fun ask() {
        val onAnswer = { isGiven: Boolean, _: NSError? ->
            answers.decided(Permission.CALENDAR, isGiven)
            if (isGiven) turnOn() else change { it.copy(isOffered = false) }
        }
        if (store.respondsToSelector(
                NSSelectorFromString("requestFullAccessToEventsWithCompletion:")
            )
        ) {
            store.requestFullAccessToEventsWithCompletion(onAnswer)
        } else {
            // Before macOS 14.
            store.requestAccessToEntityType(EKEntityType.EKEntityTypeEvent, onAnswer)
        }
    }

    private fun turnOn() {
        waitsForPermission = false
        change { it.answered(isOn = true) }
        feed.check()
    }

    private fun change(change: (CalendarSettings) -> CalendarSettings) {
        scope.launch { settings.update { it.copy(calendar = change(it.calendar)) } }
    }
}

/** Apple names this address nowhere. When it stops working, the Calendar app still opens. */
internal fun eventAddress(item: String, start: Instant, isRepeating: Boolean): String {
    val day = if (isRepeating) "${stamp.format(start.toLocalDateTime(TimeZone.UTC))}/" else ""
    return "${CALENDAR_APP}ekevent/$day$item?method=show&options=more"
}

/** Such as `20261228T093000Z`. */
private val stamp = LocalDateTime.Format {
    year()
    monthNumber()
    day()
    char('T')
    hour()
    minute()
    second()
    char('Z')
}
