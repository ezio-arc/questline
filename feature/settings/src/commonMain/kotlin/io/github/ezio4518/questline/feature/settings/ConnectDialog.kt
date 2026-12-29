package io.github.ezio4518.questline.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.window.DialogProperties
import io.github.ezio4518.questline.core.connect.ConnectProblem
import io.github.ezio4518.questline.core.connect.Login
import io.github.ezio4518.questline.core.connect.Secret
import io.github.ezio4518.questline.core.model.InboxSource
import io.github.ezio4518.questline.core.words.ConnectionTexts
import io.github.ezio4518.questline.feature.components.Notice
import io.github.ezio4518.questline.feature.components.QuestlineIcons
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import io.github.ezio4518.questline.feature.components.theme.Spacing

/** Says how to get a token and takes it. A tap beside it doesn't close it, as in a `TextDialog`. */
@Composable
internal fun ConnectDialog(
    source: InboxSource,
    isBusy: Boolean,
    problem: ConnectProblem?,
    actions: ConnectionActions
) {
    var site by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    // Not saveable, because Android writes that to the disk.
    var token by remember { mutableStateOf("") }
    val asksForSite = source == InboxSource.JIRA
    val isReady = !isBusy &&
        token.isNotBlank() &&
        (!asksForSite || site.isNotBlank() && email.isNotBlank())
    val connect = {
        if (isReady) actions.onConnect(source, Login(Secret(token), site.trim(), email.trim()))
    }
    AlertDialog(
        onDismissRequest = actions.onClose,
        confirmButton = {
            TextButton(onClick = connect, enabled = isReady) {
                Text(if (isBusy) ConnectionTexts.CONNECTING else ConnectionTexts.CONNECT)
            }
        },
        dismissButton = {
            TextButton(onClick = actions.onClose) { Text(QuestlineTheme.words.cancel) }
        },
        title = { Text(ConnectionTexts.connectTo(source)) },
        text = {
            ConnectForm(source, problem, actions.onLinkOpen) {
                LoginFields(
                    login = TypedLogin(token, site, email),
                    asksForSite = asksForSite,
                    onChange = {
                        site = it.site
                        email = it.email
                        token = it.token
                    },
                    onDone = connect
                )
            }
        },
        properties = DialogProperties(dismissOnClickOutside = false)
    )
}

/** What is in the fields. Its token must not get into the saved state either. */
internal class TypedLogin(val token: String = "", val site: String = "", val email: String = "")

@Composable
internal fun LoginFields(
    login: TypedLogin,
    asksForSite: Boolean,
    onChange: (TypedLogin) -> Unit,
    onDone: () -> Unit
) {
    if (asksForSite) {
        Field(
            value = login.site,
            onValueChange = { onChange(TypedLogin(login.token, it, login.email)) },
            label = ConnectionTexts.SITE,
            example = ConnectionTexts.SITE_EXAMPLE,
            type = KeyboardType.Uri
        )
        Field(
            value = login.email,
            onValueChange = { onChange(TypedLogin(login.token, login.site, it)) },
            label = ConnectionTexts.EMAIL,
            type = KeyboardType.Email
        )
    }
    Field(
        value = login.token,
        onValueChange = { onChange(TypedLogin(it, login.site, login.email)) },
        label = ConnectionTexts.TOKEN,
        type = KeyboardType.Password,
        onDone = onDone
    )
}

/** Apart from the dialog, because a test can't take a picture of one. */
@Composable
internal fun ConnectForm(
    source: InboxSource,
    problem: ConnectProblem?,
    onLinkOpen: (String) -> Unit,
    fields: @Composable () -> Unit
) {
    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(Spacing.s)
    ) {
        Steps(source, onLinkOpen)
        fields()
        problem?.let { Notice(it.textInForm(source), QuestlineIcons.Warning) }
    }
}

@Composable
private fun Steps(source: InboxSource, onLinkOpen: (String) -> Unit) {
    val style = MaterialTheme.typography.bodySmall
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        ConnectionTexts.steps(source).forEachIndexed { index, step ->
            Text("${index + 1}. $step", style = style)
            if (index == 0) {
                TextButton(onClick = { onLinkOpen(ConnectionTexts.tokenPage(source)) }) {
                    Text(ConnectionTexts.OPEN_PAGE)
                }
            }
        }
        ConnectionTexts.hint(source)?.let { Text(it, style = style) }
        Text(ConnectionTexts.STAYS_HERE, style = style)
        Text(ConnectionTexts.UPDATE_FIRST, style = style)
    }
}

/** @param onDone for the last field, whose keyboard then has a Done key. */
@Composable
private fun Field(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    type: KeyboardType,
    example: String? = null,
    onDone: (() -> Unit)? = null
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        placeholder = example?.let { { Text(it) } },
        visualTransformation = if (type == KeyboardType.Password) {
            PasswordVisualTransformation()
        } else {
            VisualTransformation.None
        },
        keyboardOptions = KeyboardOptions(
            autoCorrectEnabled = false,
            keyboardType = type,
            imeAction = if (onDone == null) ImeAction.Next else ImeAction.Done
        ),
        keyboardActions = KeyboardActions(
            onDone = {
                // The answer comes below the field, where the keyboard would hide it.
                defaultKeyboardAction(ImeAction.Done)
                onDone?.invoke()
            }
        ),
        singleLine = true
    )
}

private fun ConnectProblem.textInForm(source: InboxSource): String = when (this) {
    ConnectProblem.WRONG_SITE -> ConnectionTexts.WRONG_SITE
    ConnectProblem.MOVED -> ConnectionTexts.MOVED
    ConnectProblem.WRONG_TOKEN -> when (source) {
        InboxSource.JIRA -> ConnectionTexts.WRONG_LOGIN
        InboxSource.GITHUB -> ConnectionTexts.WRONG_TOKEN
    }

    ConnectProblem.NOT_ALLOWED -> ConnectionTexts.notAllowed(source)
    ConnectProblem.OFFLINE -> ConnectionTexts.OFFLINE
    ConnectProblem.BUSY, ConnectProblem.DOWN -> ConnectionTexts.BUSY
    ConnectProblem.NOT_SAVED -> ConnectionTexts.NOT_SAVED
    ConnectProblem.SOME_ITEMS, ConnectProblem.OTHER -> ConnectionTexts.FAILED
}
