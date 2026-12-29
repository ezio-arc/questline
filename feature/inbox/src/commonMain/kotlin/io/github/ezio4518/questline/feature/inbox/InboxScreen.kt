package io.github.ezio4518.questline.feature.inbox

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import io.github.ezio4518.questline.core.model.InboxItemId
import io.github.ezio4518.questline.core.model.InboxSource
import io.github.ezio4518.questline.core.words.InboxTexts
import io.github.ezio4518.questline.core.words.text
import io.github.ezio4518.questline.feature.components.Badge
import io.github.ezio4518.questline.feature.components.Notice
import io.github.ezio4518.questline.feature.components.QuestlineIcons
import io.github.ezio4518.questline.feature.components.ScreenHeader
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import io.github.ezio4518.questline.feature.components.theme.Spacing

private const val TITLE_LINES = 3

@Immutable
class InboxActions(
    val onToday: (InboxRowState) -> Unit = {},
    val onVault: (InboxRowState) -> Unit = {},
    val onDismiss: (InboxRowState) -> Unit = {},
    val onUndo: () -> Unit = {},
    val onLinkOpen: (String) -> Unit = {},
    val onSettingsOpen: () -> Unit = {}
)

/** What waits in other services, until the user says what to do with it. */
@Composable
fun InboxScreen(
    inbox: InboxState,
    actions: InboxActions,
    modifier: Modifier = Modifier,
    messageBar: @Composable () -> Unit = {}
) {
    Scaffold(modifier = modifier, snackbarHost = messageBar) { insets ->
        LazyColumn(
            modifier = Modifier.padding(insets),
            contentPadding = PaddingValues(horizontal = Spacing.xl, vertical = Spacing.l),
            verticalArrangement = Arrangement.spacedBy(Spacing.m)
        ) {
            item(key = "header", contentType = "header") {
                ScreenHeader(InboxTexts.TITLE, detail = InboxTexts.DETAIL)
            }
            items(inbox.needCare, key = { it.name }, contentType = { "care" }) { source ->
                Notice(
                    text = InboxTexts.needsCare(source),
                    icon = QuestlineIcons.SyncProblem,
                    modifier = Modifier
                        .clickable(role = Role.Button, onClick = actions.onSettingsOpen)
                )
            }
            inbox.dismissed?.let {
                item(key = "dismissed", contentType = "dismissed") { Dismissed(it, actions.onUndo) }
            }
            if (inbox.items.isEmpty()) {
                item(key = "empty", contentType = "empty") {
                    Empty(inbox.isConnected, actions.onSettingsOpen)
                }
            }
            items(inbox.items, key = { it.id.value }, contentType = { "item" }) {
                ItemCard(it, actions, Modifier.animateItem())
            }
        }
    }
}

@Composable
private fun Dismissed(item: InboxRowState, onUndo: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = InboxTexts.dismissed(item.title),
            modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            overflow = TextOverflow.Ellipsis,
            maxLines = 1,
            style = MaterialTheme.typography.bodySmall
        )
        TextButton(onClick = onUndo) { Text(InboxTexts.UNDO) }
    }
}

@Composable
private fun Empty(isConnected: Boolean, onSettingsOpen: () -> Unit) {
    Column(Modifier.padding(vertical = Spacing.l)) {
        Text(
            text = if (isConnected) InboxTexts.EMPTY else InboxTexts.NOT_CONNECTED,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyLarge
        )
        if (!isConnected) TextButton(onSettingsOpen) { Text(InboxTexts.OPEN_SETTINGS) }
    }
}

@Composable
private fun ItemCard(item: InboxRowState, actions: InboxActions, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        onClickLabel = InboxTexts.openIn(item.source),
                        onClick = { actions.onLinkOpen(item.url) }
                    )
                    .padding(start = Spacing.l, top = Spacing.l, end = Spacing.l),
                verticalArrangement = Arrangement.spacedBy(Spacing.s)
            ) {
                Text(
                    text = "${item.source.text} · ${item.key}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium
                )
                Text(
                    text = item.title,
                    overflow = TextOverflow.Ellipsis,
                    maxLines = TITLE_LINES,
                    style = MaterialTheme.typography.bodyLarge
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    item.tags.forEach { Badge(it) }
                }
            }
            FlowRow(Modifier.align(Alignment.End).padding(horizontal = Spacing.s)) {
                Action(InboxTexts.DISMISS, item, actions.onDismiss)
                Action(InboxTexts.TO_VAULT, item, actions.onVault)
                Action(InboxTexts.TO_TODAY, item, actions.onToday)
            }
        }
    }
}

@Composable
private fun Action(text: String, item: InboxRowState, onClick: (InboxRowState) -> Unit) {
    val spoken = InboxTexts.actionFor(text, item.title)
    TextButton(
        onClick = { onClick(item) },
        modifier = Modifier.semantics { contentDescription = spoken }
    ) {
        Text(text)
    }
}

@Preview
@Composable
private fun InboxPreview() {
    val item = InboxRowState(
        id = InboxItemId("a"),
        source = InboxSource.JIRA,
        key = "PLAT-12",
        title = "The export forgets the notes",
        url = "",
        tags = listOf("Bug", "To Do", "High")
    )
    QuestlineTheme { InboxScreen(InboxState(listOf(item)), InboxActions()) }
}
