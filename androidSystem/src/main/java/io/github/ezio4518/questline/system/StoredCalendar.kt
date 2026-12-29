package io.github.ezio4518.questline.system

import android.database.Cursor
import android.provider.CalendarContract
import android.provider.CalendarContract.Calendars
import io.github.ezio4518.questline.core.model.CalendarId
import io.github.ezio4518.questline.core.model.CalendarInfo

private const val GOOGLE = "com.google"

/**
 * One row of Android's calendars.
 *
 * @property id is different on every phone.
 * @property owner also how the user is called among the guests of an event.
 */
internal data class CalendarRow(
    val id: Long,
    val name: String,
    val account: String,
    val accountType: String,
    val owner: String,
    val isPrimary: Boolean
) {
    companion object {
        val COLUMNS = arrayOf(
            Calendars._ID,
            Calendars.CALENDAR_DISPLAY_NAME,
            Calendars.ACCOUNT_NAME,
            Calendars.ACCOUNT_TYPE,
            Calendars.OWNER_ACCOUNT,
            Calendars.IS_PRIMARY
        )

        /** A calendar that is only on the phone has nothing to sync. */
        const val IS_IN_USE = "${Calendars.SYNC_EVENTS} = 1 OR " +
            "${Calendars.ACCOUNT_TYPE} = '${CalendarContract.ACCOUNT_TYPE_LOCAL}'"
    }
}

internal fun Cursor.toCalendarRow() = CalendarRow(
    id = number(Calendars._ID),
    name = text(Calendars.CALENDAR_DISPLAY_NAME),
    account = text(Calendars.ACCOUNT_NAME),
    accountType = text(Calendars.ACCOUNT_TYPE),
    owner = text(Calendars.OWNER_ACCOUNT),
    isPrimary = number(Calendars.IS_PRIMARY) == 1L
)

internal fun CalendarRow.toInfo() = CalendarInfo(
    id = calendarId,
    name = name.ifBlank { account },
    account = account,
    isMain = isPrimary
)

/**
 * Made of names, so the choice of the user is still right after a move to a new phone. Only Google
 * gives each calendar an owner of its own. Exchange writes the account there for all of them.
 */
internal val CalendarRow.calendarId: CalendarId
    get() = CalendarId(
        if (accountType == GOOGLE) {
            "$account/${owner.ifBlank { name }}"
        } else {
            listOf(accountType, account, owner, name).joinToString("/")
        }
    )
