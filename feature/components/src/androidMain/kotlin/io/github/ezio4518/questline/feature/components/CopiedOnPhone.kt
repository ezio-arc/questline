package io.github.ezio4518.questline.feature.components

import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/** Android doesn't say which app a text comes from. */
private class CopiedOnPhone(private val context: Context) : Copied {
    private val clipboard = context.getSystemService(ClipboardManager::class.java)

    override fun isThere() =
        clipboard.primaryClipDescription?.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) == true

    override fun read(): CopiedText? = clipboard.primaryClip
        ?.takeIf { it.itemCount > 0 }
        ?.getItemAt(0)
        ?.coerceToText(context)
        ?.let { CopiedText(it.toString()) }
}

@Composable
internal fun copiedOnPhone(): Copied {
    val context = LocalContext.current
    return remember(context) { CopiedOnPhone(context) }
}
