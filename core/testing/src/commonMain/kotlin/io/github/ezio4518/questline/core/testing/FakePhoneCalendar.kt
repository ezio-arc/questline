package io.github.ezio4518.questline.core.testing

import io.github.ezio4518.questline.core.data.PhoneCalendar
import io.github.ezio4518.questline.core.model.CalendarId
import io.github.ezio4518.questline.core.model.CalendarInfo
import io.github.ezio4518.questline.core.model.EventItem
import io.github.ezio4518.questline.core.model.EventTime
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow

/** Calendars that a test changes by hand. [changed] tells the app about it, as the phone does. */
class FakePhoneCalendar : PhoneCalendar {
    var isAllowed = true

    /** The phone gives no answer, although it is allowed to. */
    var isBroken = false
    var calendars = emptyList<CalendarInfo>()
    var events = emptyList<EventItem>()

    private val signals = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    override val mayRead: Boolean get() = isAllowed

    fun changed() = signals.tryEmit(Unit)

    override fun changes(): Flow<Unit> = signals

    override suspend fun calendars(): List<CalendarInfo>? = calendars.takeIf {
        isAllowed &&
            !isBroken
    }

    override suspend fun events(
        calendars: Set<CalendarId>,
        from: Instant,
        to: Instant
    ): List<EventItem>? = events.filter { event ->
        val time = event.time
        val isInside = time !is EventTime.Timed || (time.start < to && time.end > from)
        event.calendarId in calendars && isInside
    }.takeIf { isAllowed && !isBroken }
}
