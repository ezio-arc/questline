package io.github.ezio4518.questline.feature.components.theme

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextPainter
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import kotlin.test.Test
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class FontTest {
    private val measurer =
        TextMeasurer(createFontFamilyResolver(), Density(1f), LayoutDirection.Ltr)

    @Test
    fun textsUseTheFontOfTheApp() {
        assertNotEquals(measure(FontFamily.Default).size, measure(questlineFont).size)
    }

    @Test
    fun aHeavierTextHasMoreInk() {
        val ink = listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold)
            .map { inkOf(measure(questlineFont, it)) }
        assertTrue(ink[0] < ink[1] && ink[1] < ink[2], "$ink")
    }

    private fun measure(font: FontFamily, weight: FontWeight = FontWeight.Normal) =
        measurer.measure(
            text = "Finish the planning document",
            style = TextStyle(fontFamily = font, fontWeight = weight, fontSize = 100.sp)
        )

    /** A weight hardly changes the width of this font, so only the drawn picture shows it. */
    private fun inkOf(text: TextLayoutResult): Int {
        val image = ImageBitmap(text.size.width, text.size.height)
        TextPainter.paint(Canvas(image), text)
        val pixels = IntArray(image.width * image.height).also(image::readPixels)
        return pixels.count { it != 0 }
    }
}
