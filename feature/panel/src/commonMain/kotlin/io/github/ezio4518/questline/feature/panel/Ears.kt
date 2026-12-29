package io.github.ezio4518.questline.feature.panel

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpSize
import io.github.ezio4518.questline.core.words.countdownText
import io.github.ezio4518.questline.feature.components.SmallRing
import io.github.ezio4518.questline.feature.components.theme.Spacing
import io.github.ezio4518.questline.feature.today.TodayState

/** What is seen beside the closed notch. */
@Immutable
data class Ears(val done: Int, val total: Int, val countdown: String?)

/** Null when there is nothing to say, so that the notch looks like any other. */
fun TodayState.ears(): Ears? {
    val countdown = upNext?.let { countdownText(it.untilStart) }
    return Ears(mainDone, mainTotal, countdown).takeIf { mainTotal > 0 || countdown != null }
}

@Composable
internal fun EarsRow(ears: Ears, notch: DpSize, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .size(notch.width + NOTCH_EAR * 2, notch.height)
            .padding(horizontal = Spacing.l),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (ears.total > 0) {
            SmallRing(ears.done, ears.total)
            Spacer(Modifier.width(Spacing.s))
            Text("${ears.done}/${ears.total}", style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.weight(1f))
        ears.countdown?.let {
            Text(
                text = it,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
