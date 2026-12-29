package io.github.ezio4518.questline.feature.components.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import kotlin.test.Test
import kotlin.test.assertTrue

/** Section 8 of the product spec: 4.5:1 for text and 3:1 for shapes, in both themes. */
class ContrastTest {
    private fun contrast(a: Color, b: Color): Float {
        val light = maxOf(a.luminance(), b.luminance())
        val dark = minOf(a.luminance(), b.luminance())
        return (light + 0.05f) / (dark + 0.05f)
    }

    private fun check(name: String, color: Color, on: Color, atLeast: Float) {
        val contrast = contrast(color.compositeOver(on), on)
        assertTrue(contrast >= atLeast, "$name is only $contrast:1")
    }

    private fun ColorScheme.surfaces() =
        listOf(background, surfaceContainer, mainRow, surfaceContainerHigh)

    /** The second one has the tones that Material makes of a wallpaper. Only its hues differ. */
    private fun schemes(dark: Boolean) =
        listOf(brandColorScheme(dark), if (dark) darkColorScheme() else lightColorScheme())

    private fun checkAll(check: (Boolean, ColorScheme, SignalColors) -> Unit) {
        for (dark in listOf(true, false)) {
            for (scheme in schemes(dark)) check(dark, scheme, signalColors(dark))
        }
    }

    @Test
    fun textIsReadable() = checkAll { dark, scheme, signals ->
        for (surface in scheme.surfaces()) {
            check("text, dark=$dark", scheme.onSurface, surface, TEXT)
            check("quiet text, dark=$dark", scheme.onSurfaceVariant, surface, TEXT)
            check("accent, dark=$dark", scheme.primary, surface, TEXT)
            val pushChip = signals.pushContainer.compositeOver(surface)
            check("push chip, dark=$dark", signals.push, pushChip, TEXT)
            val doneChip = signals.doneContainer.compositeOver(surface)
            check("done chip, dark=$dark", signals.done, doneChip, TEXT)
        }
        val badge = scheme.surfaceContainerHighest
        check("quiet badge, dark=$dark", scheme.onSurfaceVariant, badge, TEXT)
        check("button, dark=$dark", scheme.onPrimary, scheme.primary, TEXT)
        val quietButton = scheme.secondaryContainer
        check("quiet button, dark=$dark", scheme.onSecondaryContainer, quietButton, TEXT)
    }

    @Test
    fun shapesStandOut() = checkAll { dark, scheme, signals ->
        check("checkbox, dark=$dark", scheme.outline, scheme.surfaceContainer, SHAPE)
        check("main checkbox, dark=$dark", scheme.primary, scheme.mainRow, SHAPE)
        check("tick, dark=$dark", signals.onDone, signals.done, SHAPE)
        check("overdue tag, dark=$dark", signals.overdue, scheme.mainRow, SHAPE)
    }

    private companion object {
        const val TEXT = 4.5f
        const val SHAPE = 3f
    }
}
