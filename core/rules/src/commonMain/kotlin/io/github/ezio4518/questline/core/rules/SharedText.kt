package io.github.ezio4518.questline.core.rules

import io.github.ezio4518.questline.core.model.Task

internal val LINK = Regex("https?://\\S+", RegexOption.IGNORE_CASE)
internal val SPACES = Regex("\\s+")

/**
 * A browser gives the title of the page as [subject] and the link as [text]. A chat gives only a
 * [text], with a link in it or without.
 *
 * @return null when there is nothing to make a task of.
 */
fun readShared(subject: String?, text: String?): CopiedMessage? {
    val heading = subject.orEmpty().readable().trim()
    val body = text.orEmpty().readable().trim()
    val name = heading.squeezed().ifEmpty { return readMessage(body) }
    val title = name.cutTo(Task.MAX_TITLE_LENGTH)
    val parts = if (title == name) listOf(body) else listOf(heading, body).distinct()
    val notes = parts.filter(String::isNotEmpty).joinToString("\n").cutTo(Task.MAX_NOTES_LENGTH)
    return CopiedMessage(
        title = title,
        notes = notes.takeIf { it.isNotEmpty() && it.squeezed() != title }
    )
}

/** The database of the server refuses some control characters, and the whole backup with them. */
internal fun String.readable() = filter { it == '\n' || it == '\t' || !it.isISOControl() }

internal fun String.squeezed() = replace(SPACES, " ").trim()

internal fun String.site(): String? = LINK.find(this)?.value
    ?.substringAfter("://")
    ?.takeWhile { it.isLetterOrDigit() || it in ".-" }
    ?.trimEnd('.', '-')
    ?.removePrefix("www.")
    ?.takeIf(String::isNotEmpty)

/** An emoji is two characters, and half of one is no text. */
internal fun String.cutTo(length: Int): String {
    if (this.length <= length) return this
    val end = if (this[length - 1].isHighSurrogate()) length - 1 else length
    return take(end).trimEnd()
}
