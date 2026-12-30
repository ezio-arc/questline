package io.github.ezio4518.questline.feature.settings

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import io.github.ezio4518.questline.core.words.AccountTexts

@Composable
internal fun SignOutDialog(onAnswer: (TasksHere) -> Unit, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    confirmButton = {
        TextButton(onClick = { onAnswer(TasksHere.KEEP) }) { Text(AccountTexts.KEEP) }
    },
    dismissButton = {
        Cancel(onDismiss)
        TextButton(onClick = { onAnswer(TasksHere.REMOVE) }) { Text(AccountTexts.REMOVE) }
    },
    title = { Text(AccountTexts.SIGN_OUT) },
    text = { Text(AccountTexts.SIGN_OUT_QUESTION) }
)

@Composable
internal fun TasksAtRiskDialog(count: Int, onAnswer: (TasksHere) -> Unit, onDismiss: () -> Unit) =
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            Button(onClick = { onAnswer(TasksHere.KEEP) }) { Text(AccountTexts.KEEP) }
        },
        dismissButton = {
            Cancel(onDismiss)
            TextButton(
                onClick = { onAnswer(TasksHere.REMOVE_FOR_GOOD) },
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                )
            ) { Text(AccountTexts.REMOVE_FOR_GOOD) }
        },
        title = { Text(AccountTexts.TASKS_AT_RISK) },
        text = { Text(AccountTexts.tasksAtRisk(count)) }
    )
