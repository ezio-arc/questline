package io.github.ezio4518.questline.core.rules

/** One word of a text, in small letters, and its place without the marks around it. */
internal data class PlacedWord(val text: String, val range: IntRange)

internal fun String.placedWords(): List<PlacedWord> = WORD.findAll(this).mapNotNull { match ->
    val first = match.value.indexOfFirst(Char::isLetterOrDigit)
    if (first < 0) return@mapNotNull null
    val last = match.value.indexOfLast(Char::isLetterOrDigit)
    PlacedWord(
        text = match.value.substring(first..last).lowercase().replace('’', '\''),
        range = match.range.first + first..match.range.first + last
    )
}.toList()

private val WORD = Regex("""\S+""")
