package io.github.ezio4518.questline.feature.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.ezio4518.questline.feature.components.theme.Spacing
import io.github.ezio4518.questline.feature.components.theme.brandColorScheme
import io.github.ezio4518.questline.feature.components.theme.mainRow

@Composable
private fun Mac(content: @Composable BoxScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    val frame = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .size(width = 272.dp, height = 176.dp)
            .clip(frame)
            .background(colors.surfaceContainerHighest)
            .border(2.dp, colors.outlineVariant, frame),
        contentAlignment = Alignment.TopCenter,
        content = content
    )
}

@Composable
internal fun MacWithNotch() = Mac {
    BlackPanel(
        Modifier
            .background(Color.Black, RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp))
            .padding(top = Spacing.s)
    )
}

@Composable
internal fun MacWithMenuBar() = Mac {
    Column(
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .padding(horizontal = Spacing.xl, vertical = Spacing.xs),
            contentAlignment = Alignment.CenterEnd
        ) {
            Mark(Modifier.size(12.dp))
        }
        BlackPanel(Modifier.background(Color.Black, RoundedCornerShape(16.dp)))
    }
}

@Composable
private fun BlackPanel(modifier: Modifier = Modifier) = Column(
    modifier = modifier.width(176.dp).padding(Spacing.m),
    verticalArrangement = Arrangement.spacedBy(Spacing.s)
) {
    val dark = brandColorScheme(dark = true)
    Line(dark.mainRow)
    Line(dark.mainRow)
    Line(dark.surfaceContainerHighest)
}
