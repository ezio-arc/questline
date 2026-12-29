package io.github.ezio4518.questline.core.rules

/** One sentence of a message, understood. */
internal class Sentence(text: String) {
    val deadline = Deadline(text)

    /** Without what was understood, and without the words that only start a message. */
    val title: String = text.without(deadline.asked.map { it.range }).withoutOpeners().asTitle()

    val isUrgent: Boolean = text.placedWords().let { words ->
        words.indices.any { words[it].text in URGENT && !words.isDenied(it, text) }
    }

    /** Somebody wants something, and doesn't only tell. */
    val isRequest: Boolean = REQUEST in text

    val asksUntilADay: Boolean get() = isRequest && deadline.asked.isNotEmpty()
}

private fun List<PlacedWord>.isDenied(at: Int, text: String): Boolean {
    val no = subList(maxOf(0, at - WORDS_AFTER_NO), at).lastOrNull { it.text in NO }
    val isNoBefore = no != null &&
        text.substring(no.range.last, this[at].range.first).none { it in ",.;:!?" }
    return isNoBefore || getOrNull(at + 1)?.text in NO_IN_HINGLISH
}

/** `not so urgent` has one between them. */
private const val WORDS_AFTER_NO = 3
private val NO = setOf("not", "no", "nothing", "isn't", "isnt", "aren't", "don't", "dont", "never")
private val NO_IN_HINGLISH = setOf("nahi", "nahin", "nhi")
private val URGENT = setOf("urgent", "urgently", "asap", "immediately", "jaldi", "turant")

private const val ASKS_SOMEONE = """(?:can|could|would|will) you|can we"""
private const val PLEASE = "pls|please|kindly"

private val REQUEST = Regex("""\b(?:$ASKS_SOMEONE|$PLEASE)\b""", RegexOption.IGNORE_CASE)
private val SENDER = Regex("""^$NAME:\s+""")
private val LIST_MARKER = Regex("""^(?:[-*•–]|\d{1,3}[.)])(?=\s|$)\s*""")
private val OPENER = Regex(
    """^(?:(?:hey|hi|hello)(?: \p{L}+(?=[,!]| (?:$ASKS_SOMEONE|$PLEASE)\b))?|@[\w.-]+|fyi|bhai""" +
        """|$PLEASE|$ASKS_SOMEONE)(?![\p{L}\d])[\s,!.:-]*""",
    RegexOption.IGNORE_CASE
)

private fun String.withoutOpeners(): String {
    var rest = trim().replaceFirst(LIST_MARKER, "").trimStart(MARKS).replaceFirst(SENDER, "")
    while (true) {
        val shorter = rest.replaceFirst(OPENER, "")
        if (shorter == rest) return rest
        rest = shorter
    }
}

private const val EDGE_MARKS = ".,;:!?- "
private val MARKS: (Char) -> Boolean = { it in EDGE_MARKS }

internal fun String.asTitle(): String = squeezed().trim(MARKS).replaceFirstChar(Char::uppercaseChar)

private val LEFT_BY_A_CUT = Regex("""\s+(?=[,.;:!?](?:\s|$))|\(\s*\)""")

private fun String.without(ranges: List<IntRange>): String =
    filterIndexed { index, _ -> ranges.none { index in it } }.replace(LEFT_BY_A_CUT, "")
