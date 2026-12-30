package io.github.ezio4518.questline

import android.content.Context
import androidx.core.content.edit
import androidx.test.platform.app.InstrumentationRegistry
import io.github.ezio4518.questline.core.sync.Session
import io.github.ezio4518.questline.system.StoredSession
import java.security.KeyStore
import kotlin.time.Instant
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

private const val KEY = "tests-account"

/** With the real Keystore, which a test on the computer doesn't have. */
class StoredSessionOnPhoneTest {
    /** The one of the application, because only that has files of its own for the tests. */
    private val context =
        InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
    private val prefs = context.getSharedPreferences("account", Context.MODE_PRIVATE)
    private val login =
        Session("me", "me@example.com", "access", "refresh", Instant.fromEpochSeconds(0))

    private fun start() = StoredSession(context, "session", KEY)

    private fun loseTheKey() =
        KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(KEY)

    @After
    fun clean() {
        prefs.edit(commit = true) { clear() }
        loseTheKey()
    }

    @Test
    fun anUpdateKeepsTheUserSignedInAndEncryptsTheLogin() = runBlocking {
        prefs.edit(commit = true) { putString("session", Json.encodeToString(login)) }

        assertEquals(login, start().read())

        assertFalse("refresh" in prefs.all.toString())
        assertEquals(login, start().read())
    }

    @Test
    fun withoutItsKeyTheUserIsSignedOutAndCanSignInAgain() = runBlocking {
        start().write(login)
        loseTheKey()
        assertNull(start().read())

        start().write(login)
        assertEquals(login, start().read())
    }
}
