package io.github.ezio4518.questline.core.logging

/**
 * For a log that cuts a long text off. Cut at the ends of lines. Only a line that is longer than
 * [longest] itself is cut inside.
 */
fun String.inPieces(longest: Int): List<String> = lines()
    .flatMap { it.chunked(longest).ifEmpty { listOf("") } }
    .fold(emptyList()) { pieces, line ->
        val longer = pieces.lastOrNull()?.let { "$it\n$line" }
        if (longer != null && longer.length <= longest) {
            pieces.dropLast(1) + longer
        } else {
            pieces + line
        }
    }
