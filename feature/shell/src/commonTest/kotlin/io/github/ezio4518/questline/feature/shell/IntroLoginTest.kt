package io.github.ezio4518.questline.feature.shell

import io.github.ezio4518.questline.core.data.BackupState
import io.github.ezio4518.questline.core.sync.SyncProblem
import io.github.ezio4518.questline.core.sync.User
import io.github.ezio4518.questline.feature.onboarding.IntroLogin
import io.github.ezio4518.questline.feature.settings.AccountProblem
import io.github.ezio4518.questline.feature.settings.AccountState
import io.github.ezio4518.questline.feature.settings.AccountWork
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.time.Instant

class IntroLoginTest {
    private val signedIn = BackupState(User("me", "me@example.com"))
    private val before = Instant.parse("2026-12-24T10:00:00Z")

    private fun isReady(backup: BackupState, work: AccountWork? = null) =
        AccountState(backup, work).toIntroLogin().isReady

    @Test
    fun theTasksAreHereAfterTheFirstBackup() {
        assertEquals(false, isReady(signedIn))
        assertEquals(false, isReady(signedIn.copy(isRunning = true)))
        assertEquals(true, isReady(signedIn.copy(syncedAt = before)))
        assertEquals(true, isReady(signedIn.copy(isRunning = true, syncedAt = before)))
    }

    @Test
    fun aBackupThatFailedKeepsNobodyWaiting() {
        val failed = signedIn.copy(problem = SyncProblem.OFFLINE)
        assertEquals(true, isReady(failed))
        assertEquals(false, isReady(failed.copy(isRunning = true)))
    }

    @Test
    fun nobodyIsReadyBeforeTheLogin() {
        assertEquals(IntroLogin(), AccountState().toIntroLogin())
        assertEquals(false, isReady(signedIn.copy(syncedAt = before), AccountWork.SIGN_IN))
    }

    @Test
    fun aRefusedLoginSaysWhy() {
        val login = AccountState(problem = AccountProblem.SIGN_IN_FAILED).toIntroLogin()
        assertNotNull(login.problem)
        assertEquals(false, login.isSignedIn)
    }
}
