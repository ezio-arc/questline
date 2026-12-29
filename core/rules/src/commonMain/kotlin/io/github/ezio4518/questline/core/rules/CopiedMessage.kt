package io.github.ezio4518.questline.core.rules

import io.github.ezio4518.questline.core.model.Task

/**
 * What another app said, as the start of a task.
 *
 * @property asks what the text says about the task, in the words of the quick add, such as
 * `tomorrow` and `#work`.
 * @property notes null when there is no more to know than the title.
 * @property isTitledByRules the title is only the first sentence, and a [TitleWriter] can know better.
 */
data class CopiedMessage(
    val title: String,
    val asks: List<String> = emptyList(),
    val notes: String? = null,
    val isTitledByRules: Boolean = false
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
    val body = text.readable().trim()
    val said = body.withoutStamps().replace(LINK, " ")
    val words = said.words()
    val day = words.dayAsked()
    val time = words.timeAsked()
    val request = said.firstRequest(listOfNotNull(day, time))?.cutTo(Task.MAX_TITLE_LENGTH)
    val title = request ?: body.site() ?: return null
    val asks = listOfNotNull(
        day?.ask,
        time?.ask,
        "!".takeIf { words.areUrgent() },
        "#work".takeIf { isFromWork || body.linksToWork() }
    )
    val notes = body.cutTo(Task.MAX_NOTES_LENGTH)
        .takeUnless { it.squeezed().equals(title, ignoreCase = true) }
    val saysMore = request != null && !said.squeezed().equals(title, ignoreCase = true)
    return CopiedMessage(title, asks, notes, isTitledByRules = saysMore)
}

/**
 * The message with the title that a [TitleWriter] gave as its [answer].
 *
 * @return null when that is no title for this message. A model can answer with anything.
 */
fun CopiedMessage.titled(answer: String): CopiedMessage? {
    val line = answer.readable().trim().lineSequence().first().trim { it in QUOTES }
    val words = line.words()
    val inMessage = notes.orEmpty().words().toSet()
    val asked = listOfNotNull(words.dayAsked(), words.timeAsked()).filter { it.ask in asks }
    return line.without(asked).cutTo(Task.MAX_TITLE_LENGTH)
        .takeIf { title ->
            title.isNotEmpty() && words.any { it.length >= TELLING_LENGTH && it in inMessage }
        }
        ?.let { copy(title = it, isTitledByRules = false) }
}

private const val QUOTES = "\"'`*“”‘’ "

/** Shorter words, such as `the` and `for`, are in every message. */
private const val TELLING_LENGTH = 4

private fun List<String>.areUrgent() = indices.any { at ->
    this[at] in URGENT && getOrNull(at - 1) != "not"
}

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
private val LIST_MARKER = Regex("""^(?:[-*•–]|\d{1,3}[.)])(?=\s|$)\s*""")
private val OPENER = Regex(
    """^(?:(?:hey|hi|hello)(?: \p{L}+(?=[,!]))?|@[\w.-]+|fyi|pls|please|kindly|bhai""" +
        """|(?:can|could|would|will) you|can we)(?![\p{L}\d])[\s,!.:-]*""",
    RegexOption.IGNORE_CASE
)

private fun String.firstRequest(asked: List<Asked>): String? {
    val sentences = split(SENTENCE_END).map { it.asTitle(asked) }
        .filter { sentence -> sentence.any(Char::isLetterOrDigit) }
    return sentences.firstOrNull { ' ' in it } ?: sentences.firstOrNull()
}

private fun String.asTitle(asked: List<Asked>): String {
    var title = trim().replace(LIST_MARKER, "").replace(SENDER, "")
    while (true) {
        val shorter = title.replace(OPENER, "")
        if (shorter == title) break
        title = shorter
    }
    return title.without(asked)
}

private val WORK_SITES =
    listOf("slack.com", "atlassian.net", "github.com", "gitlab.com", "linear.app")

private fun String.linksToWork() = LINK.findAll(this).any { link ->
    val site = link.value.site().orEmpty()
    WORK_SITES.any { site == it || site.endsWith(".$it") }
}
