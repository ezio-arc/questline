package io.github.ezio4518.questline.update

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

private const val PREFS = "updates"
private const val TRIED = "tried"
private const val REFUSED = "refused"
private const val WAS_ASKED = "was_asked"
private const val WAITS_SINCE = "waits_since"

/** What the app remembers about its updates. It has to survive the end of the app. */
internal interface UpdateNotes {
    /** The last version that went to Android, by itself or after a tap. */
    var tried: Int

    /** The last version that Android will not take. */
    var refused: Int

    /** Whether the user has seen the screen on which installs are allowed. */
    var wasAsked: Boolean

    /** Since when a new version waits for its download, or null. */
    var waitsSince: Long?
}

/** Every change is on the disk when it returns, because an install ends the app. */
internal class StoredUpdateNotes(private val context: Context) : UpdateNotes {
    private val prefs get() = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    override var tried: Int
        get() = prefs.getInt(TRIED, 0)
        set(value) = save { putInt(TRIED, value) }

    override var refused: Int
        get() = prefs.getInt(REFUSED, 0)
        set(value) = save { putInt(REFUSED, value) }

    override var wasAsked: Boolean
        get() = prefs.getBoolean(WAS_ASKED, false)
        set(value) = save { putBoolean(WAS_ASKED, value) }

    override var waitsSince: Long?
        get() = prefs.getLong(WAITS_SINCE, 0).takeIf { it != 0L }
        set(value) = save { value?.let { putLong(WAITS_SINCE, it) } ?: remove(WAITS_SINCE) }

    private fun save(change: SharedPreferences.Editor.() -> Unit) =
        prefs.edit(commit = true, action = change)
}
