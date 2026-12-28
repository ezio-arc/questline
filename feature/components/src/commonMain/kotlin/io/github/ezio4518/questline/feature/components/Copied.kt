package io.github.ezio4518.questline.feature.components

import androidx.compose.runtime.staticCompositionLocalOf
import io.github.ezio4518.questline.core.rules.TitleWriter

/** @property isFromWork the app that it was copied in is one for work. */
data class CopiedText(val text: String, val isFromWork: Boolean = false)

/** What the user copied in another app. */
interface Copied {
    /** Android tells the user of each [read], and of none of these. */
    fun isThere(): Boolean

    fun read(): CopiedText?
}

/** Null where there is no way to get at it, as in a preview. */
val LocalCopied = staticCompositionLocalOf<Copied?> { null }

/** Null where the device has no language model for it, as in a preview. */
val LocalTitleWriter = staticCompositionLocalOf<TitleWriter?> { null }
