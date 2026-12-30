package io.github.ezio4518.questline.feature.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import io.github.ezio4518.questline.core.rules.CopiedMessage
import io.github.ezio4518.questline.core.words.CopiedTexts

/**
 * Asks the model on the device for a better title of [message], and offers to download the model.
 *
 * It leaves the screen as soon as the user changes the title, so a late answer overwrites nothing.
 */
@Composable
internal fun BetterTitle(message: CopiedMessage, onAnswer: (CopiedMessage) -> Unit) {
    val writer = LocalTitleWriter.current ?: return
    val currentOnAnswer by rememberUpdatedState(onAnswer)
    val offer = remember(writer, message) { TitleOffer(writer) }
    LaunchedEffect(offer) { offer.titleFor(message)?.let { currentOnAnswer(it) } }
    offer.step?.let { ModelOffer(it, offer::answer) }
}

@Composable
internal fun ModelOffer(step: OfferStep, onAnswer: (isWanted: Boolean) -> Unit) {
    Column {
        when (step) {
            is OfferStep.Downloading -> TextButton(onClick = {}, enabled = false) {
                Text(CopiedTexts.downloading(step.percent))
            }

            is OfferStep.Offered -> FlowRow {
                TextButton(onClick = { onAnswer(true) }) { Text(CopiedTexts.TITLES_BY_AI) }
                TextButton(onClick = { onAnswer(false) }) { Text(CopiedTexts.NOT_NOW) }
            }
        }
        val hasFailed = step is OfferStep.Offered && step.hasFailed
        Text(
            text = if (hasFailed) CopiedTexts.DOWNLOAD_FAILED else CopiedTexts.ABOUT_THE_MODEL,
            color = MaterialTheme.colorScheme.run { if (hasFailed) error else onSurfaceVariant },
            style = MaterialTheme.typography.bodySmall
        )
    }
}
