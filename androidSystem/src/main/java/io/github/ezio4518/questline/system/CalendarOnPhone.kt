package io.github.ezio4518.questline.system

import android.Manifest
import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.database.Cursor
import android.net.Uri
import android.provider.CalendarContract
import android.provider.CalendarContract.Attendees
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Instances
import io.github.ezio4518.questline.core.data.PhoneCalendar
import io.github.ezio4518.questline.core.logging.Logger
import io.github.ezio4518.questline.core.logging.warn
import io.github.ezio4518.questline.core.model.CalendarId
import io.github.ezio4518.questline.core.model.CalendarInfo
import io.github.ezio4518.questline.core.model.EventItem
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.withContext

private enum class CalendarEvent { CALENDAR_NOT_READ }

/** Android's own store of calendars. Google's app and others fill it for the accounts on the phone. */
class CalendarOnPhone(
    private val context: Context,
    private val logger: Logger,
    private val worker: CoroutineDispatcher = Dispatchers.IO
) : PhoneCalendar {
    private val resolver: ContentResolver get() = context.contentResolver

    override val mayRead: Boolean get() = context.mayReadCalendar()

    override fun changes(): Flow<Unit> {
        if (!context.mayReadCalendar()) return emptyFlow()
        return callbackFlow {
            val observer = object : ContentObserver(null) {
                override fun onChange(selfChange: Boolean) {
                    trySend(Unit)
                }
            }
            attempt {
                resolver.registerContentObserver(CalendarContract.CONTENT_URI, true, observer)
            }
            awaitClose { resolver.unregisterContentObserver(observer) }
        }
    }

    override suspend fun calendars(): List<CalendarInfo>? = withContext(worker) {
        calendarRows()?.map { it.toInfo() }?.distinctBy { it.id }
    }

    override suspend fun events(
        calendars: Set<CalendarId>,
        from: Instant,
        to: Instant
    ): List<EventItem>? = withContext(worker) {
        calendarRows()?.filter { it.calendarId in calendars }?.let { readEvents(it, from, to) }
    }

    private fun calendarRows(): List<CalendarRow>? =
        read(Calendars.CONTENT_URI, CalendarRow.COLUMNS, CalendarRow.IS_IN_USE) {
            it.toCalendarRow()
        }

    private fun readEvents(
        calendars: List<CalendarRow>,
        from: Instant,
        to: Instant
    ): List<EventItem>? {
        val time = Instances.CONTENT_URI.buildUpon().let {
            ContentUris.appendId(it, from.toEpochMilliseconds())
            ContentUris.appendId(it, to.toEpochMilliseconds())
            it.build()
        }
        val rowIds = calendars.joinToString { it.id.toString() }
        val events = read(time, EVENT_COLUMNS, "${Instances.CALENDAR_ID} IN ($rowIds)") {
            it.toEventRow()
        }?.mapNotNull { row -> row.toEventItem(calendars.associate { it.id to it.calendarId }) }
        // Without the guests, only the word "Optional" is missing.
        return events?.withGuests(
            guests = guestsOf(events).orEmpty(),
            owners = calendars.associate { it.calendarId to it.owner }
        )
    }

    private fun guestsOf(events: List<EventItem>): List<Guest>? {
        val ids = events.map { it.id.value }.distinct().joinToString()
        return read(Attendees.CONTENT_URI, Guest.COLUMNS, "${Attendees.EVENT_ID} IN ($ids)") {
            it.toGuest()
        }
    }

    /** Null when Android refuses, which it can also do right after [mayReadCalendar] said yes. */
    private fun <T : Any> read(
        from: Uri,
        columns: Array<String>,
        where: String,
        row: (Cursor) -> T
    ): List<T>? = attempt {
        resolver.query(from, columns, where, null, null)?.use { cursor ->
            generateSequence { cursor.takeIf { it.moveToNext() } }.map(row).toList()
        }
    }

    // What the calendar store of Android throws is not documented, and on a full phone it does. The
    // app can work without a calendar.
    @Suppress("TooGenericExceptionCaught")
    private fun <T> attempt(use: () -> T): T? = try {
        use()
    } catch (e: Exception) {
        logger.warn(CalendarEvent.CALENDAR_NOT_READ, e)
        null
    }
}

fun Context.mayReadCalendar(): Boolean =
    checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
