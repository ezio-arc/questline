package io.github.ezio4518.questline.feature.settings

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.ezio4518.questline.core.data.Backup
import io.github.ezio4518.questline.core.data.BackupState
import io.github.ezio4518.questline.core.data.DeviceEraser
import io.github.ezio4518.questline.core.data.Quests
import io.github.ezio4518.questline.core.logging.Logger
import io.github.ezio4518.questline.core.logging.error
import io.github.ezio4518.questline.core.rules.Command
import io.github.ezio4518.questline.core.sync.Account
import io.github.ezio4518.questline.core.sync.GoogleProof
import io.github.ezio4518.questline.core.sync.Session
import io.github.ezio4518.questline.core.sync.SyncException
import io.github.ezio4518.questline.core.sync.SyncOutcome
import io.github.ezio4518.questline.core.sync.SyncProblem
import io.github.ezio4518.questline.core.sync.User
import io.github.ezio4518.questline.feature.components.asScreenState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private enum class AccountEvent { SIGN_IN_REFUSED, ACCOUNT_NOT_DELETED }

private enum class AccountField { PROBLEM, STATUS }

private const val MAX_TRIES = 3

/** What the user is waiting for. */
enum class AccountWork { SIGN_IN, SIGN_OUT, DELETE }

/** Why the last tap on this part of the screen did nothing. */
enum class AccountProblem {
    OFFLINE,
    NO_GOOGLE,
    SIGN_IN_FAILED,
    NOT_REMOVED,

    /** The sign-out worked, but a token for another service is still on this device. */
    TOKENS_STAY,
    DELETE_OFFLINE,
    NOT_DELETED
}

/** @property otherUser the user chose this account, but the tasks here are in the backup of another. */
@Immutable
data class AccountState(
    val backup: BackupState = BackupState(),
    val work: AccountWork? = null,
    val problem: AccountProblem? = null,
    val otherUser: User? = null
) {
    val isBusy: Boolean get() = work != null
}

/** @param scope lives as long as the app, so a sign-out ends properly when the user leaves. */
class AccountViewModel(
    private val account: Account,
    private val backup: Backup,
    private val eraser: DeviceEraser,
    private val quests: Quests,
    private val logger: Logger,
    private val scope: CoroutineScope,
    worker: CoroutineDispatcher = Dispatchers.Default
) : ViewModel() {
    private class Question(val user: User, val answer: CompletableDeferred<Boolean>)

    private class Progress(val work: AccountWork? = null, val problem: AccountProblem? = null)

    private val progress = MutableStateFlow(Progress())
    private val question = MutableStateFlow<Question?>(null)

    val state: StateFlow<AccountState?> =
        combine(backup.state, progress, question) { backup, progress, question ->
            AccountState(backup, progress.work, progress.problem, question?.user)
        }.asScreenState(viewModelScope, worker)

    fun signIn(google: GoogleLogin) = run(AccountWork.SIGN_IN, viewModelScope) {
        when (val answer = google.ask()) {
            is GoogleAnswer.Proof -> signIn(answer.proof)
            GoogleAnswer.Cancelled -> null
            GoogleAnswer.Unavailable -> AccountProblem.NO_GOOGLE
            GoogleAnswer.Failed -> AccountProblem.SIGN_IN_FAILED
        }
    }

    private suspend fun signIn(proof: GoogleProof): AccountProblem? = try {
        if (account.signIn(proof, ::isWanted) != null) startBackup()
        null
    } catch (e: SyncException) {
        if (e.problem == SyncProblem.OFFLINE) {
            AccountProblem.OFFLINE
        } else {
            log(AccountEvent.SIGN_IN_REFUSED, e)
            AccountProblem.SIGN_IN_FAILED
        }
    }

    private suspend fun isWanted(user: User): Boolean {
        val asked = Question(user, CompletableDeferred())
        question.value = asked
        return try {
            asked.answer.await()
        } finally {
            question.value = null
        }
    }

    /** @param isWanted the tasks of this device go into the other account. */
    fun answerOtherUser(isWanted: Boolean) {
        question.value?.answer?.complete(isWanted)
    }

    fun backUp() {
        progress.update { if (it.work == null) Progress() else it }
        startBackup()
    }

    private fun startBackup() {
        viewModelScope.launch {
            val outcome = backup.sync()
            // On a new phone, the day is the one of the backup now, and the user is here.
            if (outcome is SyncOutcome.Done && outcome.received > 0) quests.send(Command.OpenApp)
        }
    }

    /** @param removeTasks only after all of them are on the server. */
    fun signOut(google: GoogleLogin, removeTasks: Boolean) = run(AccountWork.SIGN_OUT, scope) {
        val ended = if (removeTasks) signOutAndErase() else account.signOut()
        if (removeTasks && ended == null) {
            AccountProblem.NOT_REMOVED
        } else {
            val tokensStay = removeTasks && !eraser.disconnect()
            if (removeTasks) quests.send(Command.OpenApp)
            ended?.let { account.logOut(it) }
            google.forget()
            AccountProblem.TOKENS_STAY.takeIf { tokensStay }
        }
    }

    /** What comes in after a backup, such as a task from the panel, gets a backup of its own. */
    private suspend fun signOutAndErase(): Session? {
        var ended: Session? = null
        var triesLeft = MAX_TRIES
        while (ended == null && triesLeft > 0 && backup.sync() is SyncOutcome.Done) {
            ended = account.signOut(eraser.eraseTasks)
            triesLeft--
        }
        return ended
    }

    fun deleteAccount(google: GoogleLogin) = run(AccountWork.DELETE, scope) {
        try {
            account.delete()
            google.forget()
            null
        } catch (e: SyncException) {
            if (e.problem == SyncProblem.OFFLINE) {
                AccountProblem.DELETE_OFFLINE
            } else {
                log(AccountEvent.ACCOUNT_NOT_DELETED, e)
                AccountProblem.NOT_DELETED
            }
        }
    }

    private fun log(event: AccountEvent, cause: SyncException) = logger.error(event, cause) {
        put(AccountField.PROBLEM, cause.problem)
        cause.status?.let { put(AccountField.STATUS, it) }
    }

    /** One at a time. A second tap does nothing. */
    private fun run(
        work: AccountWork,
        scope: CoroutineScope,
        block: suspend () -> AccountProblem?
    ) {
        if (progress.value.work != null) return
        progress.value = Progress(work)
        scope.launch {
            var problem: AccountProblem? = null
            try {
                problem = block()
            } finally {
                progress.value = Progress(problem = problem)
            }
        }
    }
}
