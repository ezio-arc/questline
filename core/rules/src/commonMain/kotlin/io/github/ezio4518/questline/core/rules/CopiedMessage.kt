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
 * becomes the title, unless a later one asks for something until a day.
 *
 * @param isFromWork the app that it comes from is one for work.
 * @return null when there is nothing to make a task of.
 */
fun readMessage(text: String, isFromWork: Boolean = false): CopiedMessage? {
    val body = text.readable().trim()
    val said = body.withoutStamps().replace(LINK, " ")
    val sentences = said.split(SENTENCE_END).map(::Sentence)
    val lead = sentences.lead()
    val title = lead?.title?.cutTo(Task.MAX_TITLE_LENGTH) ?: body.site() ?: return null
    val asks = sentences.asked(lead) + listOfNotNull(
        "!".takeIf { sentences.any { it.isUrgent } },
        "#work".takeIf { isFromWork || body.linksToWork() }
    )
    val notes = body.cutTo(Task.MAX_NOTES_LENGTH)
        .takeUnless { it.squeezed().equals(title, ignoreCase = true) }
    val saysMore = lead != null && !said.squeezed().equals(title, ignoreCase = true)
    return CopiedMessage(title, asks, notes, isTitledByRules = saysMore)
}

private val SENTENCE_END = Regex("""(?<=[.?!])\s+|\n+""")

/** The sentence that is the title. */
private fun List<Sentence>.lead(): Sentence? {
    val telling = filter { it.title.any(Char::isLetterOrDigit) }
    return telling.firstOrNull { it.asksUntilADay && it.title.count(' '::equals) >= 2 }
        ?: telling.firstOrNull { ' ' in it.title }
        ?: telling.firstOrNull()
}

/**
 * The day and the time come from one sentence, or they may not belong together. The title goes
 * first, and then those that ask for something. One that names nothing else, such as `5 pm`, only
 * adds what is missing.
 */
private fun List<Sentence>.asked(lead: Sentence?): List<String> {
    val inOrder = listOfNotNull(lead) + sortedByDescending { it.isRequest }
    val main =
        inOrder.firstOrNull { it.deadline.asked.isNotEmpty() }?.deadline ?: return emptyList()
    val rest = filter { it.title.none(Char::isLetterOrDigit) }.map { it.deadline }
    val day = main.day ?: rest.firstNotNullOfOrNull { it.day }
    val time = main.time ?: rest.firstNotNullOfOrNull { it.time }
    return listOfNotNull(day?.ask, time?.ask)
}

/**
 * The message with the title that a [TitleWriter] gave as its [answer].
 *
 * @return null when that is no title for this message. A model can answer with anything.
 */
fun CopiedMessage.titled(answer: String): CopiedMessage? {
    val line = answer.readable().lineSequence().map { line -> line.trim { it in QUOTES } }
        .firstOrNull { it.isNotEmpty() && !it.endsWith(':') }
        ?.takeUnless { it.placedWords().firstOrNull()?.text in STARTS_OF_A_REFUSAL } ?: return null
    val title = line.withoutEnd(asks).asTitle().cutTo(Task.MAX_TITLE_LENGTH)
    val inMessage = notes.orEmpty().placedWords().map { it.text } - FILLERS
    val isAboutIt = title.placedWords().any { it.text in inMessage }
    return if (' ' in title && isAboutIt) copy(title = title, isTitledByRules = false) else null
}

/** Without the day and the time at its end that the [asks] name already. */
private fun String.withoutEnd(asks: List<String>): String {
    val words = placedWords()
    val last = (words.daysAsked() + words.timesAsked())
        .find { it.ask in asks && it.range.last == words.last().range.last } ?: return this
    return take(last.range.first).withoutEnd(asks)
}

private const val QUOTES = "\"'`*“”‘’ "
private val STARTS_OF_A_REFUSAL = setOf("i", "i'm", "sorry", "unfortunately")

/** Words that say nothing about what a message is about. */
private val FILLERS = (
    "a an the this that these those it its is are was be been am i i'm you your we our us me my " +
        "he she they them to of in on at by for from with without about into and or but if so " +
        "as not no can can't could will would should do does don't did have has had get need " +
        "please help thanks hi hey hello up out now just there here what when who how all any some"
    ).split(' ').toSet()

private val WORK_SITES =
    listOf("slack.com", "atlassian.net", "github.com", "gitlab.com", "linear.app")

private fun String.linksToWork() = LINK.findAll(this).any { link ->
    val site = link.value.site().orEmpty()
    WORK_SITES.any { site == it || site.endsWith(".$it") }
}
