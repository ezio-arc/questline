package io.github.ezio4518.questline.core.rules

internal fun String.words() = split(SPACES)
    .map { word -> word.lowercase().trim { !it.isLetterOrDigit() } }
    .filter(String::isNotEmpty)

/** @property said the words in the message that mean [ask]. */
internal class Asked(val ask: String, val said: List<String>)

internal fun List<String>.dayAsked(): Asked? = firstAsked { before, word, after ->
    val day = DAY_NAMES[word]?.name?.lowercase()
    when {
        // Alone, `kal` can be yesterday too.
        word == "kal" && after == "tak" -> Asked("tomorrow", listOf(word, after))
        word in FOR_TODAY -> Asked("today", listOf(word))
        word in FOR_TOMORROW -> Asked("tomorrow", listOf(word))
        // A short name is often a word of its own, such as `sat` and `sun`.
        day != null && (word == day || before in DEADLINE) -> Asked(day, listOf(word))
        else -> null
    }
}

internal fun List<String>.timeAsked(): Asked? = firstAsked { _, word, after ->
    when {
        after != null && after in HALVES && timeOf(word + after) != null ->
            Asked(word + after, listOf(word, after))
        after == "baje" -> word.toIntOrNull()?.hourInDay()?.let { Asked(it, listOf(word, after)) }
        timeOf(word) != null -> Asked(word, listOf(word))
        else -> null
    }
}

private fun List<String>.firstAsked(
    read: (before: String?, word: String, after: String?) -> Asked?
): Asked? = indices.firstNotNullOfOrNull { at ->
    val before = getOrNull(at - 1)
    if (before in NO_DEADLINE) null else read(before, this[at], getOrNull(at + 1))
}

/** `5 baje` doesn't say which half of the day it means, so it is the one when people are awake. */
private fun Int.hourInDay(): String? = when (this) {
    in 1..LAST_AFTERNOON_HOUR, NOON -> "${this}pm"
    in LAST_AFTERNOON_HOUR..NOON -> "${this}am"
    else -> null
}

internal fun String.without(asked: List<Asked>): String =
    asked.fold(this) { title, part -> title.replaceFirst(part.inTitle(), "") }
        .squeezed()
        .trim { it in ".,;:!?-" || it == ' ' }
        .replaceFirstChar(Char::uppercaseChar)

private const val NOON = 12
private const val LAST_AFTERNOON_HOUR = 7

private val FOR_TODAY = setOf("today", "tonight", "eod", "aaj")
private val FOR_TOMORROW = setOf("tomorrow", "tmrw", "tmr")
private val DEADLINE = setOf("by", "before", "on", "at", "until", "till", "this", "next")
private val NO_DEADLINE = setOf("last", "since", "past", "previous", "earlier", "every")
private val BEFORE_A_DAY = DEADLINE.joinToString("|")

/** With the words before it that make no sense alone, as in `by tomorrow`. */
private fun Asked.inTitle() = Regex(
    """(?:(?:^|\s+)(?:$BEFORE_A_DAY))*(?:^|\s+)""" +
        said.joinToString("""\s*""") { Regex.escape(it) } + """(?![\p{L}\d])""",
    RegexOption.IGNORE_CASE
)
