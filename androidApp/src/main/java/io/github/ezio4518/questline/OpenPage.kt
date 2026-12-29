package io.github.ezio4518.questline

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri

/** Shows [address] in the browser, or in the app that it belongs to. */
internal fun Context.openPage(address: String, flags: Int = 0) = try {
    startActivity(Intent(Intent.ACTION_VIEW, address.toUri()).addFlags(flags))
} catch (_: ActivityNotFoundException) {
    // A phone without a browser. There is nothing to show it in.
}
