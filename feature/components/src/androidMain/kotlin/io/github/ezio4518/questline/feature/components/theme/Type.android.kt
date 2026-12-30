package io.github.ezio4518.questline.feature.components.theme

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import io.github.ezio4518.questline.feature.components.R

/** One variable file holds every weight. */
internal actual val questlineFont: FontFamily = FontFamily(
    FONT_WEIGHTS.map { weight ->
        Font(
            resId = R.font.space_grotesk,
            weight = weight,
            variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight))
        )
    }
)
