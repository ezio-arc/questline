package io.github.ezio4518.questline.update

import android.content.pm.PackageInstaller
import io.github.ezio4518.questline.core.model.UpdateStep
import org.junit.Assert.assertEquals
import org.junit.Test

class UpdateRulesTest {
    private fun move(
        version: Int? = 8,
        isAllowed: Boolean = true,
        alwaysAsks: Boolean = false,
        tried: Int = 0
    ) = nextMove(version, isAllowed, alwaysAsks, tried)

    @Test
    fun whatHappensWithANewVersion() {
        assertEquals(NextMove.NOTHING, move(version = null))
        assertEquals(NextMove.NOTHING, move(version = null, isAllowed = false))
        assertEquals(NextMove.INSTALL, move())
        assertEquals(NextMove.INSTALL, move(tried = 7))
        assertEquals(NextMove.CONFIRM, move(tried = 8))
        assertEquals(NextMove.CONFIRM, move(alwaysAsks = true))
        assertEquals(NextMove.ALLOW, move(isAllowed = false))
        assertEquals(NextMove.ALLOW, move(isAllowed = false, alwaysAsks = true, tried = 8))
    }

    @Test
    fun theUserSeesOnlyWhatNeedsThem() {
        assertEquals(UpdateStep.ALLOW, NextMove.ALLOW.step(wasAsked = false))
        assertEquals(null, NextMove.ALLOW.step(wasAsked = true))
        assertEquals(UpdateStep.CONFIRM, NextMove.CONFIRM.step(wasAsked = true))
        assertEquals(null, NextMove.INSTALL.step(wasAsked = false))
        assertEquals(null, NextMove.NOTHING.step(wasAsked = false))
    }

    @Test
    fun onlyAnAnswerAboutTheFileIsFinal() {
        val answers = mapOf(
            PackageInstaller.STATUS_FAILURE to InstallAnswer.UP_TO_USER,
            PackageInstaller.STATUS_FAILURE_BLOCKED to InstallAnswer.REFUSED,
            PackageInstaller.STATUS_FAILURE_ABORTED to InstallAnswer.UP_TO_USER,
            PackageInstaller.STATUS_FAILURE_INVALID to InstallAnswer.REFUSED,
            PackageInstaller.STATUS_FAILURE_CONFLICT to InstallAnswer.REFUSED,
            PackageInstaller.STATUS_FAILURE_STORAGE to InstallAnswer.LATER,
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE to InstallAnswer.REFUSED,
            PackageInstaller.STATUS_FAILURE_TIMEOUT to InstallAnswer.LATER,
            PackageInstaller.STATUS_PENDING_USER_ACTION to InstallAnswer.UP_TO_USER
        )
        assertEquals(answers, answers.mapValues { (status, _) -> installAnswer(status) })
    }

    @Test
    fun mobileDataIsOnlyForAPhoneThatIsNeverOnWifi() {
        assertEquals(true, mayDownload(NetworkCost.FREE, waitedMs = 0))
        assertEquals(false, mayDownload(NetworkCost.PAID, waitedMs = 0))
        assertEquals(false, mayDownload(NetworkCost.PAID, WAIT_FOR_WIFI_MS - 1))
        assertEquals(true, mayDownload(NetworkCost.PAID, WAIT_FOR_WIFI_MS))
        assertEquals(false, mayDownload(NetworkCost.ROAMING, WAIT_FOR_WIFI_MS))
    }

    @Test
    fun aClockThatWasSetBackDoesNotHoldTheDownload() {
        assertEquals(true, mayDownload(NetworkCost.PAID, waitedMs = -1))
    }
}
