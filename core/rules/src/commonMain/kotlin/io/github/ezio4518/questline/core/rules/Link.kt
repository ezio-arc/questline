package io.github.ezio4518.questline.core.rules

/**
 * A page that a text names.
 *
 * @property range where it stands in the text.
 * @property address what to open. The text may say less, such as `www.example.com`.
 */
data class Link(val range: IntRange, val address: String)

private val ADDRESS =
    Regex("""(?<![\p{L}\d@./])(?:https?://|www\.)[^\s<>"|]+""", RegexOption.IGNORE_CASE)
private const val END_OF_SENTENCE = ".,;:!?'”’…"
private val BRACKETS = mapOf(')' to '(', ']' to '[', '}' to '{')

/** The links in a text, from first to last. A name alone, such as `example.com`, is none. */
fun linksIn(text: String): List<Link> = ADDRESS.findAll(text).mapNotNull { found ->
    val shown = found.value.withoutEndOfSentence()
    val start = found.range.first
    shown.address()?.let { Link(start until start + shown.length, it) }
}.toList()

/** The full stop behind a link belongs to the sentence, and so does a bracket around both. */
private fun String.withoutEndOfSentence(): String {
    var link = this
    while (link.isNotEmpty()) {
        val last = link.last()
        val opened = BRACKETS[last]
        val isOutside = last in END_OF_SENTENCE ||
            (opened != null && link.count { it == last } > link.count { it == opened })
        if (!isOutside) break
        link = link.dropLast(1)
    }
    return link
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
