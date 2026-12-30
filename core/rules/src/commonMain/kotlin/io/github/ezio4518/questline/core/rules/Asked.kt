package io.github.ezio4518.questline.core.rules

/**
 * A day or a time that a sentence names.
 *
 * @property ask the same in the words of the quick add.
 * @property range its place, with the words around it that make no sense alone, as in `by friday`.
 * @property isDue the sentence calls it a deadline, as with `by`.
 */
internal data class Asked(val ask: String, val range: IntRange, val isDue: Boolean)

/** What a sentence says about when. A deadline counts more than another day in it. */
internal class Deadline(text: String) {
    private val words = text.placedWords()
    val day: Asked? = words.daysAsked().mostUrgent()
    val time: Asked? = words.timesAsked().mostUrgent()

    val asked: List<Asked> = listOfNotNull(day, time)

    private fun List<Asked>.mostUrgent() = firstOrNull { it.isDue } ?: firstOrNull()
}

internal fun List<PlacedWord>.daysAsked(): List<Asked> = asked(::dayAt).ifEmpty {
    asked { at -> Phrase("today", 1, LEADS_TO_DAY).takeIf { this[at].text == END_OF_DAY } }
}

/**
 * @property ask what the words mean, as in [Asked].
 * @property count of the words.
 * @property leads the words that belong to it when they stand before it.
 */
internal class Phrase(val ask: String, val count: Int, val leads: Set<String>)

/** Each phrase that [read] finds, unless the words before it say that it is over. */
internal fun List<PlacedWord>.asked(read: (at: Int) -> Phrase?): List<Asked> {
    val found = mutableListOf<Asked>()
    var at = 0
    while (at < size) {
        val phrase = read(at)
        if (phrase == null) {
            at++
            continue
        }
        val from = startOf(phrase, at)
        val until = endAfter(at + phrase.count)
        val isDue = subList(from, at).any { it.text in DUE } || this[until - 1].text == UNTIL
        if (!isOver(from, phrase, isDue)) {
            found += Asked(phrase.ask, this[from].range.first..this[until - 1].range.last, isDue)
        }
        at = until
    }
    return found
}

private fun List<PlacedWord>.startOf(phrase: Phrase, at: Int): Int {
    var from = at
    while (from > 0 && this[from - 1].text in phrase.leads && !isNeededBefore(from - 1)) from--
    return from
}

/** `look at this` and `the rent is due` lose their sense without the last word. */
private fun List<PlacedWord>.isNeededBefore(at: Int): Boolean {
    val before = getOrNull(at - 1)?.text
    return when (this[at].text) {
        "this" -> before in WANTS_A_THING
        "due" -> before in IS
        else -> false
    }
}

/** With `EOD` behind a day, and with the Hinglish words for `until` and `on`. */
private fun List<PlacedWord>.endAfter(end: Int): Int = when {
    getOrNull(end)?.text in AFTER_IT -> end + 1
    getOrNull(end)?.text == "by" && getOrNull(end + 1)?.text == END_OF_DAY -> end + 2
    else -> end
}

private fun List<PlacedWord>.isOver(from: Int, phrase: Phrase, isDue: Boolean): Boolean {
    val before = take(from).map { it.text }
    val verb = before.dropLastWhile { it in BETWEEN || it in DAY_NAMES || timeOf(it) != null }
        .lastOrNull()
    val canBeOver = !isDue && phrase.ask !in STILL_TO_COME
    return before.lastOrNull() in NO_DEADLINE || canBeOver && verb in HAPPENED
}

private fun List<PlacedWord>.dayAt(at: Int): Phrase? {
    val word = this[at].text
    val next = getOrNull(at + 1)?.text
    val day = DAY_NAMES[word]?.name?.lowercase()
    return when {
        word == "day" && next == "after" && getOrNull(at + 2)?.text in FOR_TOMORROW ->
            Phrase(DAY_AFTER_TOMORROW, DAY_AFTER_TOMORROW.split(' ').size, LEADS_TO_DAY + "the")

        // Alone, `kal` can be yesterday too.
        word == "kal" && next == UNTIL -> Phrase(TOMORROW, 1, LEADS_TO_DAY)
        word in FOR_TODAY -> Phrase("today", 1, LEADS_TO_DAY)
        word in FOR_TOMORROW -> Phrase(TOMORROW, 1, LEADS_TO_DAY)
        // A short name is often a word of its own, such as `sat` and `sun`.
        day != null && (word == day || getOrNull(at - 1)?.text in LEADS_TO_WEEKDAY) ->
            Phrase(day, 1, LEADS_TO_WEEKDAY)

        else -> null
    }
}

private const val TOMORROW = "tomorrow"
private const val END_OF_DAY = "eod"
internal const val UNTIL = "tak"

private val FOR_TODAY = setOf("today", "tonight", "aaj")
private val FOR_TOMORROW = setOf(TOMORROW, "tmrw", "tmr")
private val STILL_TO_COME = setOf(TOMORROW, DAY_AFTER_TOMORROW)

internal val DUE = setOf("by", "before", "until", "till", "due")
private val LEADS_TO_DAY = DUE + setOf("for", END_OF_DAY)
private val LEADS_TO_WEEKDAY = LEADS_TO_DAY + setOf("on", "this", "next")
private val AFTER_IT = setOf(UNTIL, "ko", END_OF_DAY)

private val WANTS_A_THING = setOf("at", "on", "with", "to", "into", "about", "of", "in")
private val IS = setOf("is", "are", "was", "were")

private val NO_DEADLINE = setOf("last", "since", "past", "previous", "earlier", "every")
private val HAPPENED = setOf(
    "was", "were", "went", "got", "broke", "failed", "crashed", "happened", "started", "stopped",
    "ended", "moved", "shifted", "postponed", "rescheduled", "shipped"
)
private val BETWEEN = setOf("again", "down", "to", "back", "already", "twice", "on", "at")
