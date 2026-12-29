package io.github.ezio4518.questline.update

import android.content.pm.PackageInstaller
import io.github.ezio4518.questline.core.logging.LogLevel
import io.github.ezio4518.questline.core.model.UpdateStep
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class UpdatesTest {
    @get:Rule
    val folder = TemporaryFolder()

    @get:Rule
    internal val releases = FakeReleases()

    private val phone = FakePhone()
    private val notes = FakeNotes()
    private val errors = mutableListOf<String>()

    /** As a new process of the app, which knows only what is on the disk. */
    private fun start(installed: Int = 7) = Updates(
        phone,
        notes,
        UpdateFiles(folder.root),
        releases.feed,
        installed,
        logger = { if (it.level == LogLevel.ERROR) errors += it.text }
    )

    private fun files() = folder.root.list()?.toList()

    private suspend fun Updates.check() = download() && installQuietly()

    @Test
    fun aNewVersionGoesOnThePhoneByItself() = runBlocking {
        releases.publish(8)
        val updates = start()

        assertTrue(updates.check())

        assertEquals(listOf(8), phone.installed)
        assertEquals(emptyList<String>(), errors)
    }

    @Test
    fun aFullDiskLeavesTheQuietTryForLater() = runBlocking {
        releases.publish(8)
        phone.onInstall = { throw IOException("No space left on device") }
        assertFalse(start().check())
        assertEquals(0, notes.tried)

        phone.onInstall = {}
        assertTrue(start().check())
        assertEquals(listOf(8), phone.installed)
    }

    @Test
    fun aFullDiskIsToldAfterATapAndTheLineStays() = runBlocking {
        releases.publish(8)
        phone.alwaysAsks = true
        val updates = start()
        updates.check()
        phone.onInstall = { throw IOException("No space left on device") }

        updates.goOn()

        assertEquals(listOf("no room"), phone.said)
        assertEquals(UpdateStep.CONFIRM, updates.step.value)
    }

    @Test
    fun aStorageFailureOfAndroidIsNoRefusal() = runBlocking {
        releases.publish(8)
        val updates = start()
        updates.check()

        updates.answered(8, PackageInstaller.STATUS_FAILURE_STORAGE, isUserHere = false)

        assertEquals(null, updates.step.value)
        assertTrue(updates.check())
        assertEquals(listOf(8, 8), phone.installed)
    }

    @Test
    fun aRefusedVersionNeverComesBack() = runBlocking {
        releases.publish(8)
        start().run {
            check()
            answered(8, PackageInstaller.STATUS_FAILURE_INVALID, isUserHere = false)
        }

        val next = start()
        assertTrue(next.check())
        next.look()

        assertEquals(null, next.step.value)
        assertEquals(listOf(8), phone.installed)
        assertEquals(1, releases.downloads)
        assertEquals(1, errors.size)

        releases.publish(9)
        next.check()
        assertEquals(listOf(8, 9), phone.installed)
    }

    @Test
    fun aPhoneWhereNobodyMayInstallGivesUpWithoutACrash() = runBlocking {
        releases.publish(8)
        phone.onInstall = { throw SecurityException("User restriction prevents installing") }

        assertTrue(start().check())

        assertEquals(8, notes.refused)
    }

    @Test
    fun aFileWithAnotherVersionInsideIsRefused() = runBlocking {
        releases.publish(8)
        phone.holdsTheVersion = false

        assertTrue(start().check())

        assertEquals(emptyList<Int>(), phone.installed)
        assertEquals(emptyList<String>(), files())
        assertEquals(1, errors.size)
    }

    @Test
    fun whoOpensTheAppDuringTheCopyIsNotThrownOut() = runBlocking {
        releases.publish(8)
        phone.onInstall = { phone.isInUse = true }

        assertFalse(start().check())

        assertEquals(emptyList<Int>(), phone.installed)
        assertEquals(0, notes.tried)
    }

    @Test
    fun aNoOfTheUserLeavesALineToTap() = runBlocking {
        releases.publish(8)
        start().run {
            check()
            answered(8, PackageInstaller.STATUS_FAILURE_ABORTED, isUserHere = false)
            assertEquals(UpdateStep.CONFIRM, step.value)
        }

        val next = start()
        next.check()
        assertEquals(listOf(8), phone.installed)

        next.goOn()
        assertEquals(listOf(8, 8), phone.installed)
    }

    @Test
    fun thePermissionIsAskedForOnce() = runBlocking {
        releases.publish(8)
        phone.isAllowed = false
        val updates = start()
        updates.check()
        assertEquals(UpdateStep.ALLOW, updates.step.value)

        updates.goOn()
        updates.look()

        assertEquals(listOf("permission"), phone.said)
        assertEquals(null, updates.step.value)
        assertFalse(updates.isAllowed.value)
        assertTrue(updates.check())
        assertEquals(emptyList<Int>(), phone.installed)

        phone.isAllowed = true
        updates.check()
        assertEquals(listOf(8), phone.installed)
    }

    @Test
    fun theFileOfTheRunningAppGoesAway() = runBlocking {
        releases.publish(8)
        start().check()
        assertEquals(listOf("8.apk"), files())

        start(installed = 8).check()
        assertEquals(emptyList<String>(), files())
    }

    @Test
    fun mobileDataWaitsAFewDaysForWifi() = runBlocking {
        releases.publish(8)
        phone.networkCost = NetworkCost.PAID
        assertTrue(start().check())
        assertEquals(0, releases.downloads)

        phone.now += WAIT_FOR_WIFI_MS - 1
        releases.publish(9)
        start().check()
        assertEquals(0, releases.downloads)

        phone.now += 1
        start().check()
        assertEquals(listOf(9), phone.installed)
        assertEquals(null, notes.waitsSince)
    }

    @Test
    fun aBrokenReleaseIsReportedAndNotAskedForAgainAtOnce() = runBlocking {
        releases.publish(8)
        releases.loseFile(8)
        assertTrue(start().check())
        assertEquals(listOf("UPDATE_BROKEN STATUS=404"), errors)
    }

    @Test
    fun aServerInTroubleIsAskedAgainWithoutAReport() = runBlocking {
        releases.publish(8)
        releases.failWith(503)
        assertFalse(start().check())
        assertEquals(emptyList<String>(), errors)

        releases.failWith(null)
        assertTrue(start().check())
        assertEquals(listOf(8), phone.installed)
    }
}
