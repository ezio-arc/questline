package io.github.ezio4518.questline.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import io.github.ezio4518.questline.core.data.BackupState
import io.github.ezio4518.questline.core.sync.SyncProblem
import io.github.ezio4518.questline.core.sync.User
import io.github.ezio4518.questline.core.words.AccountTexts
import io.github.ezio4518.questline.core.words.ClockStyle
import io.github.ezio4518.questline.core.words.backedUpText
import io.github.ezio4518.questline.feature.components.Notice
import io.github.ezio4518.questline.feature.components.QuestlineIcons
import io.github.ezio4518.questline.feature.components.RowGroup
import io.github.ezio4518.questline.feature.components.TextDialog
import io.github.ezio4518.questline.feature.components.ValueRow
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import io.github.ezio4518.questline.feature.components.theme.Spacing
import kotlin.time.Clock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.todayIn

private enum class Question { SIGN_OUT, DELETE }

@Composable
internal fun AccountRows(
    state: AccountState,
    actions: AccountActions,
    today: LocalDate = Clock.System.todayIn(TimeZone.currentSystemDefault())
) {
    var question by rememberSaveable { mutableStateOf<Question?>(null) }
    val user = state.backup.user
    RowGroup(AccountTexts.TITLE) {
        if (user == null) {
            SignIn(state.work, actions.onSignIn)
        } else {
            SignedIn(user, state, actions, today) { question = it }
        }
        state.problem?.let {
            Notice(it.text(), QuestlineIcons.Warning, Modifier.padding(Spacing.l))
        }
    }
    state.otherUser?.let { OtherAccountDialog(it, actions.onOtherUserAnswer) }
    when (question) {
        Question.SIGN_OUT -> SignOutDialog(
            canRemove = !state.backup.isOver,
            onAnswer = { remove ->
                question = null
                actions.onSignOut(remove)
            },
            onDismiss = { question = null }
        )

        Question.DELETE -> DeleteDialog(
            onDelete = {
                question = null
                actions.onDelete()
            },
            onDismiss = { question = null }
        )

        null -> Unit
    }
}

private val BackupState.isOver: Boolean get() = problem == SyncProblem.SIGNED_OUT

@Composable
private fun SignIn(work: AccountWork?, onClick: () -> Unit) {
    Column(
        modifier = Modifier.padding(Spacing.l),
        verticalArrangement = Arrangement.spacedBy(Spacing.m)
    ) {
        Text(
            text = AccountTexts.OFFER,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium
        )
        Button(onClick = onClick, enabled = work == null) {
            Text(work?.text() ?: AccountTexts.SIGN_IN)
        }
    }
}

private fun AccountWork.text() = when (this) {
    AccountWork.SIGN_IN -> AccountTexts.SIGNING_IN
    AccountWork.SIGN_OUT -> AccountTexts.SIGNING_OUT
    AccountWork.DELETE -> AccountTexts.DELETING
}

@Composable
private fun SignedIn(
    user: User,
    state: AccountState,
    actions: AccountActions,
    today: LocalDate,
    onAsk: (Question) -> Unit
) {
    val backup = state.backup
    val isOver = backup.isOver
    ValueRow(
        title = user.email ?: AccountTexts.ACCOUNT,
        value = if (isOver) AccountTexts.SIGN_IN_AGAIN else AccountTexts.BACK_UP,
        onClick = if (isOver) actions.onSignIn else actions.onBackUp,
        detail = state.work?.text() ?: backup.status(today, QuestlineTheme.clock),
        enabled = !state.isBusy && !backup.isRunning
    )
    backup.problem?.takeUnless { backup.isRunning }?.let {
        val tap = Modifier.clickable(!state.isBusy, role = Role.Button, onClick = actions.onSignIn)
        Notice(
            text = it.text(),
            icon = QuestlineIcons.SyncProblem,
            modifier = (if (isOver) tap else Modifier).padding(Spacing.l)
        )
    }
    ValueRow(
        title = AccountTexts.SIGN_OUT,
        value = "",
        onClick = { onAsk(Question.SIGN_OUT) },
        enabled = !state.isBusy
    )
    if (!isOver) {
        ValueRow(
            title = AccountTexts.DELETE,
            value = "",
            onClick = { onAsk(Question.DELETE) },
            detail = AccountTexts.DELETE_DETAIL,
            enabled = !state.isBusy
        )
    }
}

private fun BackupState.status(today: LocalDate, clock: ClockStyle): String = when {
    isRunning -> AccountTexts.RUNNING

    else -> syncedAt?.toLocalDateTime(TimeZone.currentSystemDefault())
        ?.let { backedUpText(it, today, clock) } ?: AccountTexts.NOT_YET
}

private fun SyncProblem.text() = when (this) {
    SyncProblem.OFFLINE -> AccountTexts.OFFLINE
    SyncProblem.SIGNED_OUT -> AccountTexts.SIGNED_OUT
    SyncProblem.APP_TOO_OLD -> AccountTexts.APP_TOO_OLD
    SyncProblem.PAUSED -> AccountTexts.PAUSED
    SyncProblem.OTHER -> AccountTexts.FAILED
}

fun AccountProblem.text(): String = when (this) {
    AccountProblem.OFFLINE -> AccountTexts.SIGN_IN_OFFLINE
    AccountProblem.NO_GOOGLE -> AccountTexts.NO_GOOGLE
    AccountProblem.SIGN_IN_FAILED -> AccountTexts.SIGN_IN_FAILED
    AccountProblem.NOT_REMOVED -> AccountTexts.NOT_REMOVED
    AccountProblem.TOKENS_STAY -> AccountTexts.TOKENS_STAY
    AccountProblem.DELETE_OFFLINE -> AccountTexts.DELETE_OFFLINE
    AccountProblem.NOT_DELETED -> AccountTexts.NOT_DELETED
}

/** @param canRemove false when nobody can tell whether the backup has all of the tasks. */
@Composable
private fun SignOutDialog(
    canRemove: Boolean,
    onAnswer: (removeTasks: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { onAnswer(false) }) {
                Text(if (canRemove) AccountTexts.KEEP else AccountTexts.SIGN_OUT)
            }
        },
        dismissButton = {
            Cancel(onDismiss)
            if (canRemove) {
                TextButton(onClick = { onAnswer(true) }) { Text(AccountTexts.REMOVE) }
            }
        },
        title = { Text(AccountTexts.SIGN_OUT) },
        text = {
            Text(
                if (canRemove) {
                    AccountTexts.SIGN_OUT_QUESTION
                } else {
                    AccountTexts.SIGN_OUT_AFTER_THE_END
                }
            )
        }
    )
}

@Composable
private fun OtherAccountDialog(user: User, onAnswer: (isWanted: Boolean) -> Unit) {
    AlertDialog(
        onDismissRequest = { onAnswer(false) },
        confirmButton = {
            TextButton(onClick = { onAnswer(true) }) { Text(AccountTexts.USE_OTHER_ACCOUNT) }
        },
        dismissButton = { Cancel { onAnswer(false) } },
        title = { Text(AccountTexts.OTHER_ACCOUNT) },
        text = { Text(AccountTexts.otherAccountQuestion(user.email)) }
    )
}

@Composable
private fun DeleteDialog(onDelete: () -> Unit, onDismiss: () -> Unit) = TextDialog(
    title = AccountTexts.DELETE,
    text = "",
    onSave = { onDelete() },
    onDismiss = onDismiss,
    isOneLine = true,
    canSave = { it.trim().equals(AccountTexts.DELETE_WORD, ignoreCase = true) },
    message = AccountTexts.DELETE_QUESTION,
    saveText = AccountTexts.DELETE
)

@Composable
private fun Cancel(onClick: () -> Unit) =
    TextButton(onClick = onClick) { Text(QuestlineTheme.words.cancel) }
