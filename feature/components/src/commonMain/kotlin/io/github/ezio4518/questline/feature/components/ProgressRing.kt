package io.github.ezio4518.questline.feature.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme

private val RING_SIZE = 46.dp
private val RING_WIDTH = 4.dp
private val SMALL_RING_SIZE = 14.dp
private val SMALL_RING_WIDTH = 3.dp
private const val FULL_TURN = 360f
private const val TOP = -90f

/**
 * How much of the first tier is done. It grows with the font size, so the number always fits.
 *
 * TalkBack reads only the progress. The words belong in a text beside it.
 */
@Composable
fun ProgressRing(done: Int, total: Int, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val fraction by animateFloatAsState(
        targetValue = partOf(done, total),
        animationSpec = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow)
    )
    Box(
        modifier = modifier
            .size(RING_SIZE * LocalDensity.current.fontScale)
            .ring(RING_WIDTH) { fraction }
            .clearAndSetSemantics {
                progressBarRangeInfo =
                    ProgressBarRangeInfo(done.toFloat(), 0f..maxOf(total, 1).toFloat())
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "$done/$total",
            color = colors.onSurface,
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

/** The ring alone, for a place that is as low as a line of text. The numbers belong beside it. */
@Composable
fun SmallRing(done: Int, total: Int, modifier: Modifier = Modifier) {
    Box(modifier.size(SMALL_RING_SIZE).ring(SMALL_RING_WIDTH) { partOf(done, total) })
}

private fun partOf(done: Int, total: Int): Float = if (total == 0) 0f else done.toFloat() / total

/** @param part is read only while drawing. A spring can go past both of its ends. */
@Composable
private fun Modifier.ring(thickness: Dp, part: () -> Float): Modifier {
    val colors = MaterialTheme.colorScheme
    return drawBehind {
        drawRing(colors.surfaceContainerHighest, turn = 1f, thickness)
        drawRing(colors.primary, turn = part().coerceIn(0f, 1f), thickness)
    }
}

private fun DrawScope.drawRing(color: Color, turn: Float, thickness: Dp) {
    if (turn == 0f) return
    val width = thickness.toPx()
    drawArc(
        color = color,
        startAngle = TOP,
        sweepAngle = FULL_TURN * turn,
        useCenter = false,
        topLeft = Offset(width / 2, width / 2),
        size = Size(size.width - width, size.height - width),
        style = Stroke(width, cap = StrokeCap.Round)
    )
}

@Preview
@Composable
private fun ProgressRingPreview() {
    QuestlineTheme { ProgressRing(done = 1, total = 4) }
}
