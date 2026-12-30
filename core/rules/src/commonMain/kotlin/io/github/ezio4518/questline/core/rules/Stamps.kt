package io.github.ezio4518.questline.core.rules

private const val CLOCK = """\d{1,2}:\d{2}(?::\d{2})?(?:\s?[AaPp][Mm])?"""

/**
 * The time of a message at its start: `[24/12, 10:32 am]` from WhatsApp on a phone,
 * `[10:32, 24/12/2026]` from the one on the web, and `[15:12]` from Teams.
 */
private val STAMP_BEFORE = Regex("""^\[[^\]]*$CLOCK[\d\s,./-]*]\s*""")
private val SENDER_AFTER_STAMP = Regex("""^[^:]+:\s+""")

/** `Ravi  [10:32 AM]` in a line of its own, as Slack copies it. */
private val STAMPED_NAME = Regex("""^.*\[$CLOCK]$""")
private val STAMP = Regex("^$CLOCK$")

internal const val NAME = """@?\p{Lu}[\p{L}.'’-]*(?: \p{Lu}[\p{L}.'’-]*){0,2}"""
private val ONLY_A_NAME = Regex("^$NAME$")

/** Without the time of the message itself, which is no deadline, and without its sender. */
internal fun String.withoutStamps(): String {
    val kept = mutableListOf<String>()
    var hasHeader = false
    for (line in lines().map(String::trim)) {
        val message = line.replaceFirst(STAMP_BEFORE, "")
        val isHeader = when {
            STAMP.matches(line) -> {
                val hasSender = kept.lastOrNull()?.let(ONLY_A_NAME::matches) == true
                if (hasSender) kept.removeAt(kept.lastIndex)
                hasSender || hasHeader || kept.isEmpty()
            }

            message != line -> ONLY_A_NAME.matches(message)
            else -> STAMPED_NAME.matches(line)
        }
        hasHeader = hasHeader || isHeader
        if (!isHeader) {
            kept += if (message == line) line else message.replaceFirst(SENDER_AFTER_STAMP, "")
        }
    }
    return kept.joinToString("\n").ifBlank { this }
}
