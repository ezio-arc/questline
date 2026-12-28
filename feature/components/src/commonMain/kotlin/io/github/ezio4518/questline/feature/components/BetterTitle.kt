package io.github.ezio4518.questline.feature.components

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import io.github.ezio4518.questline.core.rules.CopiedMessage
import io.github.ezio4518.questline.core.rules.titled
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme

private enum class Model { UNKNOWN, CAN_BE_DOWNLOADED, DOWNLOADING, DOWNLOADED }

/**
 * Asks the model on the device for a better title of [message], and offers to download the model.
 *
 * It leaves the screen as soon as the user changes the title, so a late answer overwrites nothing.
 */
@Composable
internal fun BetterTitle(message: CopiedMessage, onAnswer: (CopiedMessage) -> Unit) {
    val writer = LocalTitleWriter.current ?: return
    val currentOnAnswer by rememberUpdatedState(onAnswer)
    var model by remember { mutableStateOf(Model.UNKNOWN) }
    LaunchedEffect(writer, message, model) {
        when (model) {
            Model.UNKNOWN, Model.DOWNLOADED -> {
                val better = message.notes?.let { writer.titleFor(it) }?.let(message::titled)
                when {
                    better != null -> currentOnAnswer(better)
                    model == Model.UNKNOWN && writer.needsDownload() ->
                        model = Model.CAN_BE_DOWNLOADED
                }
            }

            Model.DOWNLOADING ->
                model = if (writer.download()) Model.DOWNLOADED else Model.CAN_BE_DOWNLOADED

            Model.CAN_BE_DOWNLOADED -> Unit
        }
    }
    if (model == Model.CAN_BE_DOWNLOADED || model == Model.DOWNLOADING) {
        ModelOffer(isDownloading = model == Model.DOWNLOADING) { model = Model.DOWNLOADING }
    }
}

@Composable
internal fun ModelOffer(isDownloading: Boolean, onDownload: () -> Unit) {
    val words = QuestlineTheme.words
    Column {
        TextButton(onClick = onDownload, enabled = !isDownloading) {
            Text(if (isDownloading) words.titlesDownloading else words.titlesByAi)
        }
        Text(
            text = words.titlesByAiHelp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
    }
}
