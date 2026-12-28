package io.github.ezio4518.questline.core.rules

import io.github.ezio4518.questline.core.model.Task

/**
 * What another app said, as the start of a task.
 *
 * @property asks what the text says about the task, in the words of the quick add, such as
 * `tomorrow` and `#work`.
 * @property notes null when there is no more to know than the title.
 */
data class CopiedMessage(
    val title: String,
    val asks: List<String> = emptyList(),
    val notes: String? = null
)

/**
 * Reads a message of a chat, by fixed rules alone.
 *
 * It looks for a day, a time and a word like `urgent`. The first sentence that says something
 * becomes the title.
 *
 * @param isFromWork the app that it comes from is one for work.
 * @return null when there is nothing to make a task of.
 */
fun readMessage(text: String, isFromWork: Boolean = false): CopiedMessage? {
    val body = text.readable()
    val said = body.withoutStamps().replace(LINK, " ")
    val words = said.split(SPACES).map { word -> word.lowercase().trim { !it.isLetterOrDigit() } }
        .filter(String::isNotEmpty)
    val day = words.dayAsked()
    val time = words.timeAsked()
    val title = said.firstRequest(listOfNotNull(day, time))?.cutTo(Task.MAX_TITLE_LENGTH)
        ?: body.site()
        ?: return null
    val asks = listOfNotNull(
        day?.ask,
        time?.ask,
        "!".takeIf { words.areUrgent() },
        "#work".takeIf { isFromWork || body.linksToWork() }
    )
    val notes = body.cutTo(Task.MAX_NOTES_LENGTH)
        .takeUnless { it.squeezed().equals(title, ignoreCase = true) }
    return CopiedMessage(title, asks, notes)
}

/** @property said the words in the message that mean [ask]. */
private class Asked(val ask: String, val said: List<String>)

private fun List<String>.dayAsked(): Asked? = firstAsked { before, word, after ->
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

private fun List<String>.timeAsked(): Asked? = firstAsked { _, word, after ->
    when {
        after in HALVES &&
            timeOf(
                word + after
            ) != null -> Asked(word + after, listOf(word, after!!))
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

private fun List<String>.areUrgent() = indices.any { at ->
    this[at] in URGENT && getOrNull(at - 1) != "not"
}

private const val NOON = 12
private const val LAST_AFTERNOON_HOUR = 7

private val FOR_TODAY = setOf("today", "tonight", "eod", "aaj")
private val FOR_TOMORROW = setOf("tomorrow", "tmrw", "tmr")
private val DEADLINE = setOf("by", "before", "on", "at", "until", "till", "this", "next")
private val NO_DEADLINE = setOf("last", "since", "past", "previous", "earlier", "every")
private val URGENT = setOf("urgent", "urgently", "asap", "immediately", "jaldi", "turant")

private const val CLOCK = """\d{1,2}:\d{2}(?::\d{2})?(?:\s?[AaPp][Mm])?"""

/** `[24/12, 10:32 am] Ravi: ...`, as WhatsApp copies it. */
private val STAMP_BEFORE = Regex("""^\[[^\]]*$CLOCK]\s*""")

/** `Ravi  [10:32 AM]` in a line of its own, as Slack copies it. */
private val STAMPED_NAME = Regex("""^.*\[$CLOCK]$""")
private val STAMP = Regex("^$CLOCK$")

/** Without the time of the message itself, which is no deadline. */
private fun String.withoutStamps(): String {
    val kept = mutableListOf<String>()
    for (line in lines().map(String::trim)) {
        when {
            // The line above it is the name of the sender.
            STAMP.matches(line) -> kept.removeLastOrNull()
            !STAMPED_NAME.matches(line) -> kept += line.replace(STAMP_BEFORE, "")
        }
    }
    return kept.joinToString("\n").ifBlank { this }
}

private val SENTENCE_END = Regex("""(?<=[.?!])\s+|\n+""")
private val SENDER = Regex("""^@?\p{Lu}[\p{L}.]*(?: \p{Lu}[\p{L}.]*){0,2}:\s+""")
private val OPENER = Regex(
    """^(?:(?:hey|hi|hello)(?: \p{L}+(?=[,!]))?|@[\w.-]+|fyi|pls|please|kindly|bhai""" +
        """|(?:can|could|would|will) you|can we)(?![\p{L}\d])[\s,!.:-]*""",
    RegexOption.IGNORE_CASE
)

private fun String.firstRequest(asked: List<Asked>): String? {
    val sentences = split(SENTENCE_END).map { it.asTitle(asked) }.filter(String::isNotEmpty)
    return sentences.firstOrNull { ' ' in it } ?: sentences.firstOrNull()
}

private fun String.asTitle(asked: List<Asked>): String {
    var title = trim().replace(SENDER, "")
    while (true) {
        val shorter = title.replace(OPENER, "")
        if (shorter == title) break
        title = shorter
    }
    for (it in asked) title = title.replaceFirst(it.inTitle(), "")
    return title.squeezed().trim { it in ".,;:!?-" || it == ' ' }
        .replaceFirstChar(Char::uppercaseChar)
}

private val BEFORE_A_DAY = DEADLINE.joinToString("|")

/** With the words before it that make no sense alone, as in `by tomorrow`. */
private fun Asked.inTitle() = Regex(
    """(?:(?:^|\s+)(?:$BEFORE_A_DAY))*(?:^|\s+)""" +
        said.joinToString("""\s*""") { Regex.escape(it) } + """(?![\p{L}\d])""",
    RegexOption.IGNORE_CASE
)

private val WORK_SITES =
    listOf("slack.com", "atlassian.net", "github.com", "gitlab.com", "linear.app")

private fun String.linksToWork() = LINK.findAll(this).any { link ->
    val site = link.value.site().orEmpty()
    WORK_SITES.any { site == it || site.endsWith(".$it") }
}
