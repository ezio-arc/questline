package io.github.ezio4518.questline

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri

/** Shows [address] in the browser, or in the app that it belongs to. */
internal fun Context.openPage(address: String) = try {
    // The edge panel is no screen, and Android starts another app from there only with this flag.
    val page = Intent(Intent.ACTION_VIEW, address.toUri())
    startActivity(page.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
} catch (_: ActivityNotFoundException) {
    // A phone without a browser. There is nothing to show it in.
}
