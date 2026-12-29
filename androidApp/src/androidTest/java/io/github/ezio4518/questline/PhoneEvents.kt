package io.github.ezio4518.questline

import android.Manifest.permission.READ_CALENDAR
import android.Manifest.permission.WRITE_CALENDAR
import android.app.UiAutomation
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.net.Uri
import android.provider.CalendarContract
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import androidx.annotation.RequiresApi
import androidx.test.platform.app.InstrumentationRegistry
import io.github.ezio4518.questline.core.model.CalendarId
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.TimeZone
import org.junit.rules.ExternalResource

private const val ACCOUNT = "me@questline.test"
private const val NAME = "Test calendar"

/** What the app calls the calendar of the tests. */
val TEST_CALENDAR = CalendarId("LOCAL/$ACCOUNT/$ACCOUNT/$NAME")

/** A calendar of its own in the phone's real store. Only tests write into it. */
@RequiresApi(29)
class PhoneEvents : ExternalResource() {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val phone: UiAutomation = instrumentation.uiAutomation
    private var calendar = 0L

    override fun before() {
        calendar = change {
            val values = ContentValues().apply {
                put(Calendars.ACCOUNT_NAME, ACCOUNT)
                put(Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
                put(Calendars.OWNER_ACCOUNT, ACCOUNT)
                put(Calendars.NAME, ACCOUNT)
                put(Calendars.CALENDAR_DISPLAY_NAME, NAME)
                put(Calendars.CALENDAR_ACCESS_LEVEL, Calendars.CAL_ACCESS_OWNER)
                put(Calendars.SYNC_EVENTS, 1)
            }
            ContentUris.parseId(checkNotNull(insert(CALENDARS, values)))
        }
    }

    override fun after() {
        change { delete(ContentUris.withAppendedId(CALENDARS, calendar), null, null) }
    }

    fun add(title: String, inMinutes: Int): Uri =
        add(title, startMs = System.currentTimeMillis() + inMinutes * MINUTE_MS)

    /** Whatever the time is, such an event lies in a single day. */
    fun addAtNoon(title: String, inDays: Long): Uri {
        val noon = LocalDate.now().plusDays(inDays).atTime(LocalTime.NOON)
        return add(title, startMs = noon.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())
    }

    private fun add(title: String, startMs: Long): Uri = change {
        val values = ContentValues().apply {
            put(Events.CALENDAR_ID, calendar)
            put(Events.TITLE, title)
            put(Events.DTSTART, startMs)
            put(Events.DTEND, startMs + HALF_HOUR_MS)
            put(Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
        }
        checkNotNull(insert(Events.CONTENT_URI, values))
    }

    fun rename(event: Uri, title: String) {
        change { update(event, ContentValues().apply { put(Events.TITLE, title) }, null, null) }
    }

    private fun <T> change(change: ContentResolver.() -> T): T {
        phone.adoptShellPermissionIdentity(READ_CALENDAR, WRITE_CALENDAR)
        try {
            return instrumentation.targetContext.contentResolver.change()
        } finally {
            phone.dropShellPermissionIdentity()
        }
    }

    private companion object {
        const val MINUTE_MS = 60_000L
        const val HALF_HOUR_MS = 30 * MINUTE_MS

        /** Only an account may add a calendar, or somebody who says to be one. */
        val CALENDARS: Uri = Calendars.CONTENT_URI.buildUpon()
            .appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER, "true")
            .appendQueryParameter(Calendars.ACCOUNT_NAME, ACCOUNT)
            .appendQueryParameter(Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
            .build()
    }
}
