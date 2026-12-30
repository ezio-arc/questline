package io.github.ezio4518.questline.feature.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import io.github.ezio4518.questline.core.model.AppSettings
import io.github.ezio4518.questline.core.words.settings
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme

/** The question of the first start, and the switch in Settings that takes the answer back. */
@Composable
fun ShareUsageRow(
    isShared: Boolean,
    isPhone: Boolean,
    onChange: ((AppSettings) -> AppSettings) -> Unit,
    modifier: Modifier = Modifier
) {
    val words = QuestlineTheme.words
    val texts = remember(words) { words.settings }
    SwitchRow(
        title = texts.shareUsage,
        checked = isShared,
        onCheckedChange = { on -> onChange { it.copy(shareUsage = on) } },
        modifier = modifier,
        detail = texts.shareUsageDetail(isPhone)
    )
}
