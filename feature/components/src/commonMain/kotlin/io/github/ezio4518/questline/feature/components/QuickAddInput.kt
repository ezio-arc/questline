package io.github.ezio4518.questline.feature.components

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.saveable.Saver
import io.github.ezio4518.questline.core.model.Area
import io.github.ezio4518.questline.core.model.Task
import io.github.ezio4518.questline.core.rules.AREA_WORDS
import io.github.ezio4518.questline.core.rules.CopiedMessage
import io.github.ezio4518.questline.core.rules.QuickAdd
import io.github.ezio4518.questline.core.rules.orIn
import io.github.ezio4518.questline.core.rules.parseQuickAdd
import kotlinx.datetime.LocalDate

/**
 * What the user typed, and the highlights that they tapped away.
 *
 * @property ignored places in [text] that stay part of the title.
 * @property notes null while the user didn't ask for a field for them.
 * @property area what the user tapped. A `#work` in the text counts more.
 * @property added places of the words that a message brought. The user never typed them.
 * @property untitled the copied message, until its title is a good one or the user changed it.
 * @property isFilled a message of another app started it, and the user changed nothing since. Only
 * such an input may make way for the next message.
 * @property foundNothing the user asked for what they copied, and there was no text in it.
 */
@Immutable
data class QuickAddInput(
    val text: String = "",
    val ignored: Set<IntRange> = emptySet(),
    val added: Set<IntRange> = emptySet(),
    val notes: String? = null,
    val area: Area? = null,
    val untitled: CopiedMessage? = null,
    val isFilled: Boolean = false,
    val foundNothing: Boolean = false
) {
    /** Nothing is lost when it goes away. */
    val isBlank: Boolean get() = text.isBlank() && notes.isNullOrBlank()

    fun read(today: LocalDate): QuickAdd =
        parseQuickAdd(text, today, ignored).orIn(area).copy(notes = notes?.trim()?.ifEmpty { null })

    /** The words of the user stay in the title. Those that a message [added] go. */
    fun without(token: QuickAdd.Token): QuickAddInput {
        if (added.none { it.isIn(token.range) }) {
            return copy(
                ignored = ignored.plusElement(token.range),
                untitled = null,
                isFilled = false
            )
        }
        val from = if (token.range.first > 0) token.range.first - 1 else 0
        return edited(text.removeRange(from..token.range.last))
    }

    fun without(tokens: List<QuickAdd.Token>): QuickAddInput =
        // From the end, so that the other places stay the same.
        tokens.sortedByDescending { it.range.first }
            .fold(this) { input, token -> input.without(token) }

    /** The same input in [area]. A `#work` leaves the text, or it would still count more. */
    fun inArea(area: Area?, today: LocalDate): QuickAddInput {
        var input = this
        while (true) {
            val word = input.read(today).tokens.find { it.kind == QuickAdd.Kind.AREA } ?: break
            input = input.edited(input.text.withoutWord(word.range))
        }
        val message = untitled?.let {
            it.copy(asks = it.asks.filterNot { ask -> ask in AREA_WORDS })
        }
        return input.copy(area = area, untitled = message, isFilled = false)
    }

    /** For a message, whose `#work` was not the choice of the user. An [area] that was is kept. */
    fun orInArea(area: Area?, today: LocalDate): QuickAddInput =
        if (area == null) this else inArea(area, today).copy(isFilled = isFilled)

    /**
     * The same input after the user typed. A tapped-away word moves along with its text, and
     * counts again once the user changes it.
     */
    fun edited(newText: String): QuickAddInput {
        val sameStart = text.commonPrefixWith(newText).length
        val sameEnd = text.drop(sameStart).commonSuffixWith(newText.drop(sameStart)).length
        val changedUntil = text.length - sameEnd
        val shift = newText.length - text.length
        val keep = { places: Set<IntRange> ->
            places.mapNotNull { range ->
                when {
                    range.last < sameStart -> range
                    range.first >= changedUntil -> range.first + shift..range.last + shift
                    else -> null
                }
            }.toSet()
        }
        return copy(
            text = newText,
            ignored = keep(ignored),
            added = keep(added),
            untitled = null,
            isFilled = false,
            foundNothing = false
        )
    }

    /** The same input after the user asked for a field for notes, or typed in it. */
    fun withNotes(newNotes: String): QuickAddInput =
        copy(notes = newNotes, isFilled = false, foundNothing = false)

    /** The same input with a better title of its message. What the user changed since stays. */
    fun titledBy(message: CopiedMessage, today: LocalDate): QuickAddInput =
        of(message, today).copy(area = area, notes = notes, isFilled = isFilled)

    companion object {
        /** [text] as it is. No word of it is taken for a day or a tier. */
        fun plain(text: String, today: LocalDate): QuickAddInput {
            var input = QuickAddInput(text)
            // Without the first `9am`, a second one counts, so one round is not enough.
            while (true) {
                val tokens = input.read(today).tokens
                if (tokens.isEmpty()) return input
                input = input.without(tokens)
            }
        }

        /** What the message asks for stands behind its title, where the user can tap it away. */
        fun of(message: CopiedMessage, today: LocalDate): QuickAddInput {
            val title = plain(message.title, today)
            // Or `working on` would take the day behind it for its own.
            val lastWord = title.text.placeOfLastWord()
            var text = title.text
            val added = message.asks.map { ask ->
                val from = text.length + 1
                text += " $ask"
                from..<text.length
            }
            return title.copy(
                text = text,
                ignored = title.ignored.plusElement(lastWord),
                added = added.toSet(),
                notes = message.notes,
                untitled = message.takeIf { it.isTitledByRules },
                isFilled = true
            )
        }

        /** @param message null when there was no text in what the user copied. */
        fun ofCopied(message: CopiedMessage?, today: LocalDate): QuickAddInput =
            message?.let { of(it, today) } ?: QuickAddInput(foundNothing = true)

        val Saver: Saver<QuickAddInput, Any> = QuickAddInputSaver
    }
}

/** Takes one of the spaces around the word along, so that the words beside it stay apart. */
private fun String.withoutWord(range: IntRange): String = when {
    getOrNull(range.last + 1) == ' ' -> removeRange(range.first..range.last + 1)
    getOrNull(range.first - 1) == ' ' -> removeRange(range.first - 1..range.last)
    else -> removeRange(range)
}

/**
 * What to show when a message [filled] in the form and there is a [draft] already. What the user
 * typed or changed by hand stays, and an older message makes way.
 */
fun draftFor(filled: QuickAddInput?, draft: QuickAddInput?): QuickAddInput {
    val own = draft?.takeIf { !it.isBlank && !it.isFilled }
    return own ?: filled ?: draft ?: QuickAddInput()
}

private fun String.placeOfLastWord() = lastIndexOf(' ') + 1..lastIndex

private fun IntRange.isIn(other: IntRange) = first >= other.first && last <= other.last

internal val QuickAdd.isTooLong: Boolean get() = title.length > Task.MAX_TITLE_LENGTH

internal val QuickAdd.hasTooLongNotes: Boolean
    get() = areNotesTooLong(notes.orEmpty())

internal val QuickAdd.canBeAdded: Boolean
    get() = title.isNotEmpty() && !isTooLong && !hasTooLongNotes

/** Only what is left after the trim is saved, so the rest doesn't count. */
fun areNotesTooLong(typed: String): Boolean = typed.trim().length > Task.MAX_NOTES_LENGTH

/** A text without line breaks, for a field of one line. A pasted text can bring some. */
fun String.onOneLine(): String = replace(LINE_BREAKS, " ")

private val LINE_BREAKS = Regex("""\s*[\r\n]+\s*""")
