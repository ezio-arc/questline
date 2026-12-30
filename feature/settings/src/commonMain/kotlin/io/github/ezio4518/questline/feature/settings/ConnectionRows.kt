package io.github.ezio4518.questline.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import io.github.ezio4518.questline.core.connect.ConnectProblem
import io.github.ezio4518.questline.core.data.ConnectionState
import io.github.ezio4518.questline.core.model.InboxSource
import io.github.ezio4518.questline.core.words.ConnectionTexts
import io.github.ezio4518.questline.core.words.text
import io.github.ezio4518.questline.feature.components.Notice
import io.github.ezio4518.questline.feature.components.QuestlineIcons
import io.github.ezio4518.questline.feature.components.RowGroup
import io.github.ezio4518.questline.feature.components.ValueRow
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import io.github.ezio4518.questline.feature.components.theme.Spacing

@Composable
internal fun ConnectionRows(state: ConnectionsState, actions: ConnectionActions) {
    var leaving by rememberSaveable { mutableStateOf<InboxSource?>(null) }
    RowGroup(ConnectionTexts.TITLE) {
        state.all.forEach { connection ->
            ConnectionRow(connection, actions.onOpen, onLeave = { leaving = it })
        }
        state.open?.let { source ->
            ConnectDialog(
                source = source,
                isBusy = state.isBusy,
                problem = state.problem,
                actions = actions
            )
        }
        leaving?.let { source ->
            DisconnectDialog(
                source = source,
                onDisconnect = {
                    leaving = null
                    actions.onDisconnect(source)
                },
                onDismiss = { leaving = null }
            )
        }
    }
}

@Composable
private fun ConnectionRow(
    connection: ConnectionState,
    onOpen: (InboxSource) -> Unit,
    onLeave: (InboxSource) -> Unit
) {
    val source = connection.source
    val name = connection.name
    Column {
        ValueRow(
            title = source.text,
            value = if (name == null) ConnectionTexts.CONNECT else ConnectionTexts.DISCONNECT,
            onClick = { if (name == null) onOpen(source) else onLeave(source) },
            detail = name?.let(ConnectionTexts::connectedAs) ?: ConnectionTexts.offer(source)
        )
        connection.problem?.let { problem ->
            Notice(
                text = problem.textInRow(source),
                icon = QuestlineIcons.SyncProblem,
                modifier = Modifier.padding(Spacing.l)
            )
            if (problem.needsUser) {
                TextButton(
                    onClick = { onOpen(source) },
                    modifier = Modifier.padding(horizontal = Spacing.s)
                ) {
                    Text(ConnectionTexts.CONNECT_AGAIN)
                }
            }
        }
    }
}

/** For a login that has worked before. */
private fun ConnectProblem.textInRow(source: InboxSource): String = when (this) {
    ConnectProblem.WRONG_TOKEN -> ConnectionTexts.ENDED
    ConnectProblem.NOT_ALLOWED -> ConnectionTexts.notAllowed(source)
    ConnectProblem.OFFLINE -> ConnectionTexts.OFFLINE_NOW
    ConnectProblem.MOVED -> ConnectionTexts.MOVED
    ConnectProblem.SOME_ITEMS -> ConnectionTexts.SOME_ITEMS
    ConnectProblem.NOT_SAVED -> ConnectionTexts.NOT_DISCONNECTED
    else -> ConnectionTexts.FAILED_NOW
}

@Composable
private fun DisconnectDialog(source: InboxSource, onDisconnect: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDisconnect) { Text(ConnectionTexts.DISCONNECT) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(QuestlineTheme.words.cancel) }
        },
        title = { Text(source.text) },
        text = { Text(ConnectionTexts.disconnectQuestion(source)) }
    )
}
