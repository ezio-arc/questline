package io.github.ezio4518.questline.system

import android.content.ActivityNotFoundException
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import android.provider.CalendarContract.Events
import android.provider.Settings
import android.widget.Toast
import io.github.ezio4518.questline.core.model.EventLink
import io.github.ezio4518.questline.core.words.CalendarTexts

/** Opens the event in the phone's calendar app. */
fun eventIntent(event: EventLink): Intent {
    val place = ContentUris.withAppendedId(Events.CONTENT_URI, event.id.value.toLong())
    return Intent(Intent.ACTION_VIEW, place)
        .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, event.start.toEpochMilliseconds())
        .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, event.end.toEpochMilliseconds())
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}

/** The accounts of the phone. A Google account brings its calendar along. */
fun accountsIntent(): Intent = Intent(Settings.ACTION_SYNC_SETTINGS)

/** Where a permission can still be given after Android stopped asking. */
fun Context.appSettingsIntent(): Intent = Intent(
    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
    Uri.fromParts("package", packageName, null)
)

/** Some phones have no app for [screen], such as one without a calendar app. */
fun Context.openIfPossible(screen: Intent) = try {
    startActivity(screen)
} catch (_: ActivityNotFoundException) {
    Toast.makeText(applicationContext, CalendarTexts.NO_APP, Toast.LENGTH_SHORT).show()
}
