package io.github.ezio4518.questline.feature.components.theme

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.usePinned
import platform.Foundation.NSBundle
import platform.Foundation.NSData
import platform.Foundation.dataWithContentsOfFile
import platform.posix.memcpy

private const val FONT_NAME = "space_grotesk"

/** The app has to bring the font file with it. Without the file, texts use the system font. */
internal actual val questlineFont: FontFamily = fontFile()?.let(::familyOf) ?: FontFamily.Default

/** One variable file holds every weight. */
private fun familyOf(file: ByteArray) = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold).map { weight ->
        Font(
            identity = "$FONT_NAME-${weight.weight}",
            data = file,
            weight = weight,
            variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight))
        )
    }
)

private fun fontFile(): ByteArray? = NSBundle.mainBundle
    .pathForResource(FONT_NAME, ofType = "ttf")
    ?.let { NSData.dataWithContentsOfFile(it) }
    ?.toByteArray()

@OptIn(ExperimentalForeignApi::class)
private fun NSData.toByteArray() = ByteArray(length.toInt()).also { copy ->
    if (copy.isNotEmpty()) copy.usePinned { memcpy(it.addressOf(0), bytes, length.convert()) }
}
