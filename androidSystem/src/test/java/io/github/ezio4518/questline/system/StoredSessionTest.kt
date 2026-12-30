package io.github.ezio4518.questline.system

import io.github.ezio4518.questline.core.sync.Session
import io.github.ezio4518.questline.core.sync.SessionLockedException
import java.security.ProviderException
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

private const val OLD_NAME = "session"

private class FakeLock : TextLock {
    var key: Int? = 1
    var isBusy = false

    override fun close(text: String): String? = if (isBusy) null else "$key:${text.reversed()}"

    override fun open(locked: String): String? {
        if (isBusy) throw LockRefusedException(ProviderException())
        return locked.takeIf { it.startsWith("$key:") }?.substringAfter(":")?.reversed()
    }
}

class StoredSessionTest {
    private val login = Session(
        userId = "me",
        email = "me@example.com",
        accessToken = "access",
        refreshToken = "refresh",
        expiresAt = Instant.parse("2026-12-30T10:00:00Z"),
        syncedAt = Instant.parse("2026-12-30T09:00:00Z")
    )
    private val oldForm = Json.encodeToString(login)
    private val prefs = FakePrefs()
    private val lock = FakeLock()

    private fun start(name: String = OLD_NAME) = StoredSession({ prefs }, lock, name)

    private fun assertNoTokenCanBeRead() {
        assertFalse(prefs.texts.toString(), login.refreshToken in prefs.texts.toString())
    }

    @Test
    fun aLoginIsStillThereAfterARestartAndNobodyElseCanReadIt() = runTest {
        start().write(login)

        assertEquals(login, start().read())
        assertNoTokenCanBeRead()
    }

    @Test
    fun aLoginToAnotherServerNeitherSeesThisOneNorEndsIt() = runTest {
        start().write(login)

        assertNull(start("debug").read())
        start("debug").write(null)

        assertEquals(login, start().read())
    }

    @Test
    fun anUpdateKeepsTheUserSignedInAndLeavesNoOldForm() = runTest {
        prefs.texts[OLD_NAME] = oldForm

        assertEquals(login, start().read())

        assertNoTokenCanBeRead()
        assertFalse(OLD_NAME in prefs.texts)
        assertEquals(login, start().read())
    }

    @Test
    fun anUpdateOnAPhoneThatCannotEncryptNowTriesAgainAtTheNextStart() = runTest {
        prefs.texts[OLD_NAME] = oldForm
        lock.isBusy = true
        assertEquals(login, start().read())
        assertTrue(OLD_NAME in prefs.texts)

        lock.isBusy = false
        assertEquals(login, start().read())
        assertNoTokenCanBeRead()
    }

    @Test
    fun aNewLoginReplacesTheOldForm() = runTest {
        prefs.texts[OLD_NAME] = oldForm
        val next = login.copy(userId = "you")

        start().write(next)

        assertEquals(next, start().read())
        assertNoTokenCanBeRead()
    }

    @Test
    fun withoutItsKeyTheUserIsSignedOutAndCanSignInAgain() = runTest {
        start().write(login)
        lock.key = 2

        assertNull(start().read())

        start().write(login)
        assertEquals(login, start().read())
    }

    @Test
    fun aKeystoreThatRefusesNowIsNotASignOut() = runTest {
        start().write(login)
        lock.isBusy = true
        try {
            start().read()
            fail("It can't know whether somebody is signed in")
        } catch (_: SessionLockedException) {
            lock.isBusy = false
        }
        assertEquals(login, start().read())
    }

    @Test
    fun aLoginThatCannotBeEncryptedIsNotStoredAtAll() = runTest {
        start().write(login)
        lock.isBusy = true

        start().write(login.copy(userId = "you"))

        assertEquals(emptyMap<String, String>(), prefs.texts)
    }

    @Test
    fun aSignOutLeavesNothing() = runTest {
        start().write(login)
        assertNotEquals(emptyMap<String, String>(), prefs.texts)

        start().write(null)

        assertEquals(emptyMap<String, String>(), prefs.texts)
        assertNull(start().read())
    }

    @Test
    fun aDamagedOldFormIsRemoved() = runTest {
        prefs.texts[OLD_NAME] = "{"

        assertNull(start().read())
        assertEquals(emptyMap<String, String>(), prefs.texts)
    }
}
