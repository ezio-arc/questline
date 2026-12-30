package io.github.ezio4518.questline.mac

import io.github.ezio4518.questline.core.data.PhoneCalendar
import io.github.ezio4518.questline.core.model.CalendarId
import io.github.ezio4518.questline.core.model.CalendarInfo
import io.github.ezio4518.questline.core.model.EventId
import io.github.ezio4518.questline.core.model.EventItem
import io.github.ezio4518.questline.core.model.EventResponse
import io.github.ezio4518.questline.core.model.EventTime
import io.github.ezio4518.questline.core.model.EventType
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.withContext
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toKotlinInstant
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.toNSDate
import platform.EventKit.EKAuthorizationStatusFullAccess
import platform.EventKit.EKCalendar
import platform.EventKit.EKCalendarType
import platform.EventKit.EKEntityType
import platform.EventKit.EKEvent
import platform.EventKit.EKEventAvailabilityFree
import platform.EventKit.EKEventStatusCanceled
import platform.EventKit.EKEventStore
import platform.EventKit.EKEventStoreChangedNotification
import platform.EventKit.EKParticipant
import platform.EventKit.EKParticipantRole
import platform.EventKit.EKParticipantStatus
import platform.Foundation.NSNotificationCenter

/** The calendars of the Calendar app. It fills them for the accounts in the System Settings. */
internal class CalendarOnMac(private val store: EKEventStore) : PhoneCalendar {
    override val mayRead: Boolean get() = mayReadCalendar()

    override fun changes(): Flow<Unit> {
        if (!mayReadCalendar()) return emptyFlow()
        return callbackFlow {
            val center = NSNotificationCenter.defaultCenter
            val observer = center.addObserverForName(EKEventStoreChangedNotification, null, null) {
                trySend(Unit)
            }
            awaitClose { center.removeObserver(observer) }
        }
    }

    override suspend fun calendars(): List<CalendarInfo>? = read {
        val main = store.defaultCalendarForNewEvents?.calendarIdentifier
        stored().map { it.toInfo(isDefault = it.calendarIdentifier == main) }
    }

    override suspend fun events(
        calendars: Set<CalendarId>,
        from: Instant,
        to: Instant
    ): List<EventItem>? = read {
        val chosen = stored().filter { CalendarId(it.calendarIdentifier) in calendars }
        // For macOS, an empty list means all calendars.
        if (chosen.isEmpty()) {
            emptyList()
        } else {
            val time =
                store.predicateForEventsWithStartDate(from.toNSDate(), to.toNSDate(), chosen)
            store.eventsMatchingPredicate(time).filterIsInstance<EKEvent>()
                .mapNotNull { it.toItem(TimeZone.currentSystemDefault()) }
        }
    }

    private fun stored() = store.calendarsForEntityType(EKEntityType.EKEntityTypeEvent)
        .filterIsInstance<EKCalendar>()

    private suspend fun <T> read(use: () -> T): T? =
        withContext(Dispatchers.IO) { if (mayReadCalendar()) use() else null }
}

/** From macOS 14 on, an app can also have the right to only add events. That isn't enough. */
internal fun mayReadCalendar(): Boolean =
    EKEventStore.authorizationStatusForEntityType(EKEntityType.EKEntityTypeEvent) ==
        EKAuthorizationStatusFullAccess

private fun EKCalendar.toInfo(isDefault: Boolean): CalendarInfo {
    val account = source?.title.orEmpty()
    return CalendarInfo(
        id = CalendarId(calendarIdentifier),
        name = title.ifBlank { account },
        account = account,
        isMain = isDefault || isMain(title, account, allowsContentModifications)
    )
}

/**
 * macOS often calls the account of Google just "Google", and only the calendar has the address. The
 * ones that other people share have an address too, but the user can only read those.
 */
internal fun isMain(name: String, account: String, isEditable: Boolean): Boolean =
    name == account || isEditable && '@' in name

/** Null for an event that was called off. */
internal fun EKEvent.toItem(zone: TimeZone): EventItem? {
    val id = eventIdentifier.takeIf { status != EKEventStatusCanceled }
    val start = startDate?.toKotlinInstant()
    val end = endDate?.toKotlinInstant()
    if (id == null || start == null || end == null) return null
    val people = attendees.orEmpty().filterIsInstance<EKParticipant>()
    val user = people.find { it.currentUser }
    val isBirthday = calendar?.type == EKCalendarType.EKCalendarTypeBirthday
    return EventItem(
        id = EventId(id),
        calendarId = CalendarId(calendar?.calendarIdentifier.orEmpty()),
        title = title.orEmpty().trim(),
        time = eventTime(start, end, allDay, zone),
        type = if (isBirthday) EventType.BIRTHDAY else EventType.DEFAULT,
        response = user?.participantStatus.toResponse(),
        optional = user?.participantRole == EKParticipantRole.EKParticipantRoleOptional,
        takesTime = availability != EKEventAvailabilityFree,
        hasGuests = people.any { !it.currentUser },
        repeats = hasRecurrenceRules
    )
}

/** macOS ends an event of whole days one second before the last midnight. */
internal fun eventTime(start: Instant, end: Instant, isAllDay: Boolean, zone: TimeZone): EventTime {
    if (!isAllDay) return EventTime.Timed(start, maxOf(start, end))
    val first = start.toLocalDateTime(zone).date
    val last = maxOf(start, end - 1.seconds).toLocalDateTime(zone).date
    return EventTime.AllDay(first, last.plus(1, DateTimeUnit.DAY))
}

/** An event without guests has no answer, and it is the user's own. */
private fun EKParticipantStatus?.toResponse(): EventResponse = when (this) {
    EKParticipantStatus.EKParticipantStatusDeclined -> EventResponse.DECLINED
    EKParticipantStatus.EKParticipantStatusPending -> EventResponse.NEEDS_ACTION
    EKParticipantStatus.EKParticipantStatusTentative -> EventResponse.TENTATIVE
    else -> EventResponse.ACCEPTED
}
