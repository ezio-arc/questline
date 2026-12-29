package io.github.ezio4518.questline.feature.components

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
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
 * @property untitled the copied message, until its title is a good one or the user changed it.
 * @property isFilled a message of another app started it, and the user changed nothing since. Only
 * such an input may make way for the next message.
 */
@Immutable
data class QuickAddInput(
    val text: String = "",
    val ignored: Set<IntRange> = emptySet(),
    val notes: String? = null,
    val area: Area? = null,
    val untitled: CopiedMessage? = null,
    val isFilled: Boolean = false
) {
    /** Nothing is lost when it goes away. */
    val isBlank: Boolean get() = text.isBlank() && notes.isNullOrBlank()

    fun read(today: LocalDate): QuickAdd =
        parseQuickAdd(text, today, ignored).orIn(area).copy(notes = notes?.trim()?.ifEmpty { null })

    fun without(token: QuickAdd.Token): QuickAddInput =
        copy(ignored = ignored.plusElement(token.range), untitled = null, isFilled = false)

    fun without(tokens: List<QuickAdd.Token>): QuickAddInput =
        tokens.fold(this) { input, token -> input.without(token) }

    /** The same input in [area]. A `#work` leaves the text, or it would still count more. */
    fun inArea(area: Area?, today: LocalDate): QuickAddInput {
        var input = this
        while (true) {
            val word = input.read(today).tokens.find { it.kind == QuickAdd.Kind.AREA } ?: break
            input = input.edited(input.text.removeRange(word.range).trimEnd())
        }
        val message = untitled?.let {
            it.copy(asks = it.asks.filterNot { ask -> ask in AREA_WORDS })
        }
        return input.copy(area = area, untitled = message, isFilled = false)
    }

    /**
     * The same input after the user typed. A tapped-away word moves along with its text, and
     * counts again once the user changes it.
     */
    fun edited(newText: String): QuickAddInput {
        val sameStart = text.commonPrefixWith(newText).length
        val sameEnd = text.drop(sameStart).commonSuffixWith(newText.drop(sameStart)).length
        val changedUntil = text.length - sameEnd
        val shift = newText.length - text.length
        val kept = ignored.mapNotNull { range ->
            when {
                range.last < sameStart -> range
                range.first >= changedUntil -> range.first + shift..range.last + shift
                else -> null
            }
        }
        return copy(
            text = newText,
            ignored = kept.toSet(),
            untitled = null,
            isFilled = false
        )
    }

    /** The same input after the user asked for a field for notes, or typed in it. */
    fun withNotes(newNotes: String): QuickAddInput = copy(notes = newNotes, isFilled = false)

    /** The same input with a better title of its message. What the user changed since stays. */
    fun titledBy(message: CopiedMessage, today: LocalDate): QuickAddInput =
        of(message, today).copy(area = area, notes = notes, isFilled = isFilled)

    companion object {
        /** Where the pairs of places start in what [Saver] saves. */
        private const val PLACES_FROM = 4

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
            return title.copy(
                text = (listOf(title.text) + message.asks).joinToString(" "),
                notes = message.notes,
                untitled = message.takeIf { it.isTitledByRules },
                isFilled = true
            )
        }

        /** Android can keep only simple values, such as a list of texts and numbers. */
        val Saver: Saver<QuickAddInput, Any> = listSaver<QuickAddInput, Any?>(
            save = { input ->
                buildList {
                    add(input.text)
                    add(input.notes)
                    add(input.area?.name)
                    add(input.isFilled)
                    input.ignored.forEach {
                        add(it.first)
                        add(it.last)
                    }
                }
            },
            restore = { saved ->
                val places = saved.drop(PLACES_FROM).chunked(2) { (from, to) ->
                    (from as Int)..(to as Int)
                }
                QuickAddInput(
                    text = saved[0] as String,
                    ignored = places.toSet(),
                    notes = saved[1] as String?,
                    area = (saved[2] as String?)?.let(Area::valueOf),
                    isFilled = saved[3] as Boolean
                )
            }
        )
    }
}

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
