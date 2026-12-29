package io.github.ezio4518.questline.core.rules

/**
 * A page that a text names.
 *
 * @property range where it stands in the text.
 * @property address what to open. The text may say less, such as `www.example.com`.
 */
data class Link(val range: IntRange, val address: String)

/** Android's `\s` has them in it. The one of Kotlin/Native doesn't, and it can't exclude `\p{Z}`. */
private const val WEB_SPACES = """\u00A0\u1680\u2000-\u200A\u2028\u2029\u202F\u205F\u3000"""
private val ADDRESS = Regex(
    """(?<![\p{L}\d@./])(?:https?://|www\.)[^\s$WEB_SPACES<>"|]+""",
    RegexOption.IGNORE_CASE
)
private const val END_OF_SENTENCE = ".,;:!?'”’…"
private val BRACKETS = mapOf(')' to '(', ']' to '[', '}' to '{', '>' to '<')

/** Chats and Markdown put them around a text to make it bold and the like. */
private const val MARKS = "*_~`"

/** The links in a text, from first to last. A name alone, such as `example.com`, is none. */
fun linksIn(text: String): List<Link> = ADDRESS.findAll(text).mapNotNull { found ->
    val start = found.range.first
    val shown = found.value.withoutEndOfSentence(text.openedBefore(start))
    shown.address()?.let { Link(start until start + shown.length, it) }
}.toList()

/** The name of the site, such as `example.com`, or null when there is none. */
internal val Link.site: String?
    get() = address.substringAfter("://")
        .takeWhile { it.isLetterOrDigit() || it in ".-" }
        .trimEnd('.', '-')
        .lowercase()
        .removePrefix("www.")
        .takeIf(String::isNotEmpty)

/** What a text says beside its links. Brackets and marks around a link go with it. */
internal fun String.withoutLinks(): String = buildString {
    val text = this@withoutLinks
    var from = 0
    for (link in linksIn(text)) {
        var start = link.range.first
        var end = link.range.last + 1
        while (start > from && end < text.length && text[start - 1].opensFor(text[end])) {
            start--
            end++
        }
        append(text, from, start).append(' ')
        from = end
    }
    append(text, from, text.length)
}

private fun Char.opensFor(closing: Char) =
    this == BRACKETS[closing] || (this == closing && this in MARKS)

private fun String.openedBefore(index: Int): String {
    var from = index
    while (from > 0 && (this[from - 1] in MARKS || this[from - 1] in BRACKETS.values)) from--
    return substring(from, index)
}

/**
 * The full stop behind a link belongs to the sentence, and so does a bracket or a mark around both.
 */
private fun String.withoutEndOfSentence(openedBefore: String): String {
    val neverOpened = BRACKETS.mapValuesTo(mutableMapOf()) { (closing, opening) ->
        count { it == closing } - count { it == opening }
    }
    var opened = openedBefore
    var end = length
    while (end > 0) {
        val last = this[end - 1]
        val surplus = neverOpened[last] ?: 0
        when {
            last in END_OF_SENTENCE -> Unit
            surplus > 0 -> neverOpened[last] = surplus - 1
            last in opened -> opened = opened.substringAfter(last)
            else -> break
        }
        end--
    }
    return take(end)
}

/** Phones start a sentence with a capital, and Android finds no browser for `Https`. */
private fun String.address(): String? {
    val scheme = substringBefore("://", missingDelimiterValue = "").lowercase()
    val rest = substringAfter("://")
    return when {
        scheme.isNotEmpty() -> "$scheme://$rest".takeIf { rest.isNotEmpty() }
        '.' in rest.substringAfter('.') -> "https://$rest"
        else -> null
    }
}
