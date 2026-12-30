package io.github.ezio4518.questline.feature.components

import androidx.compose.runtime.staticCompositionLocalOf
import io.github.ezio4518.questline.core.rules.CopiedMessage
import io.github.ezio4518.questline.core.rules.TitleWriter
import io.github.ezio4518.questline.core.rules.readMessage

/** @property isFromWork it seems to come from an app for work. No system says so for sure. */
data class CopiedText(val text: String, val isFromWork: Boolean = false)

/** What the user copied in another app. */
interface Copied {
    /** Android tells the user of each [read], and of none of these. */
    fun isThere(): Boolean

    fun read(): CopiedText?
}

/** Null when there is no text to make a task of. */
fun Copied.message(): CopiedMessage? = read()?.let { readMessage(it.text, it.isFromWork) }

/** Null where there is no way to get at it, as in a preview. */
val LocalCopied = staticCompositionLocalOf<Copied?> { null }

/**
 * Null only in a preview and in a test. On a device without a language model, there is one that
 * answers nothing.
 */
val LocalTitleWriter = staticCompositionLocalOf<TitleWriter?> { null }
