package io.github.ezio4518.questline.feature.settings

import io.github.ezio4518.questline.core.data.Backup
import io.github.ezio4518.questline.core.data.DeviceEraser
import io.github.ezio4518.questline.core.data.Quests
import io.github.ezio4518.questline.core.rules.Command
import io.github.ezio4518.questline.core.sync.Account
import io.github.ezio4518.questline.core.sync.Session
import io.github.ezio4518.questline.core.sync.SyncOutcome
import kotlinx.coroutines.flow.first

private const val MAX_TRIES = 3

/** What happens to the tasks on this device when the user signs out. */
enum class TasksHere {
    KEEP,

    /** Only after all of them are on the server. */
    REMOVE,

    /** The user knows that some are on no server. */
    REMOVE_FOR_GOOD
}

/** Ends the login, and removes the tasks from this device when the user wants that. */
internal class SignOut(
    private val account: Account,
    private val backup: Backup,
    private val eraser: DeviceEraser,
    private val quests: Quests
) {
    /** How many tasks no backup can save any more, or null while the login goes on. */
    suspend fun tasksAtRisk(): Int? =
        if (backup.state.first().isOver) eraser.tasksNotBackedUp() else null

    /** @return what went wrong, or null. */
    suspend fun run(google: GoogleLogin, tasks: TasksHere): AccountProblem? {
        val removeTasks = tasks != TasksHere.KEEP
        val ended = when (tasks) {
            TasksHere.KEEP -> account.signOut()
            TasksHere.REMOVE -> endAfterABackup()
            TasksHere.REMOVE_FOR_GOOD ->
                account.signOut { eraser.eraseTasks(true) }
        }
        if (removeTasks && ended == null) return AccountProblem.NOT_REMOVED
        val tokensStay = removeTasks && !eraser.disconnect()
        if (removeTasks) quests.send(Command.OpenApp)
        ended?.let { account.logOut(it) }
        google.forget()
        return AccountProblem.TOKENS_STAY.takeIf { tokensStay }
    }

    /** What comes in after a backup, such as a task from the panel, gets a backup of its own. */
    private suspend fun endAfterABackup(): Session? {
        var ended: Session? = null
        var triesLeft = MAX_TRIES
        while (ended == null && triesLeft > 0 && backup.sync() is SyncOutcome.Done) {
            ended = account.signOut { eraser.eraseTasks(false) }
            triesLeft--
        }
        return ended
    }
}
