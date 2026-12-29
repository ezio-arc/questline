package io.github.ezio4518.questline.feature.components

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import io.github.ezio4518.questline.core.model.Area
import io.github.ezio4518.questline.core.rules.CopiedMessage

private enum class Saved { TEXT, NOTES, AREA, IS_FILLED, FOUND_NOTHING, IGNORED, ADDED, UNTITLED }

/** Android can keep only simple values, such as texts and lists of them. */
internal val QuickAddInputSaver: Saver<QuickAddInput, Any> = listSaver<QuickAddInput, Any?>(
    save = { input ->
        Saved.entries.map { value ->
            when (value) {
                Saved.TEXT -> input.text
                Saved.NOTES -> input.notes
                Saved.AREA -> input.area?.name
                Saved.IS_FILLED -> input.isFilled
                Saved.FOUND_NOTHING -> input.foundNothing
                Saved.IGNORED -> input.ignored.toNumbers()
                Saved.ADDED -> input.added.toNumbers()
                Saved.UNTITLED -> input.untitled?.toTexts()
            }
        }
    },
    restore = { saved ->
        QuickAddInput(
            text = saved[Saved.TEXT.ordinal] as String,
            ignored = saved[Saved.IGNORED.ordinal].toPlaces(),
            added = saved[Saved.ADDED.ordinal].toPlaces(),
            notes = saved[Saved.NOTES.ordinal] as String?,
            area = (saved[Saved.AREA.ordinal] as String?)?.let(Area::valueOf),
            untitled = (saved[Saved.UNTITLED.ordinal] as List<*>?)?.toMessage(),
            isFilled = saved[Saved.IS_FILLED.ordinal] as Boolean,
            foundNothing = saved[Saved.FOUND_NOTHING.ordinal] as Boolean
        )
    }
)

private fun Set<IntRange>.toNumbers() = flatMap { listOf(it.first, it.last) }.toIntArray()

private fun Any?.toPlaces(): Set<IntRange> =
    (this as IntArray).toList().chunked(2) { (from, to) -> from..to }.toSet()

private fun CopiedMessage.toTexts() = ArrayList(listOf(title, notes) + asks)

/** Only a message without a good title is saved. */
private fun List<*>.toMessage(): CopiedMessage {
    val (title, notes) = this
    val asks = drop(2).filterIsInstance<String>()
    return CopiedMessage(title as String, asks, notes as String?, isTitledByRules = true)
}
