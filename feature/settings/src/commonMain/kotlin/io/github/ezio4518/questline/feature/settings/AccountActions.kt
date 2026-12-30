package io.github.ezio4518.questline.feature.settings

/** What the user can do with the account. */
class AccountActions(
    val onSignIn: () -> Unit = {},
    val onBackUp: () -> Unit = {},
    val onSignOut: (TasksHere) -> Unit = {},
    val onTasksAtRiskForget: () -> Unit = {},
    val onDelete: () -> Unit = {},
    val onOtherUserAnswer: (isWanted: Boolean) -> Unit = {}
)
