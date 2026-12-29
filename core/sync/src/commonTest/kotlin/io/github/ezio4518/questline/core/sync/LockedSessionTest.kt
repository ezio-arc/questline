package io.github.ezio4518.questline.core.sync

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

/** As when the user closes the question of the Keychain on a Mac. */
class LockedSessionTest {
    private var now = Instant.parse("2026-12-26T08:00:00Z")
    private val clock = object : Clock {
        override fun now() = now
    }
    private val saved = Session("me", "a@b.c", "access", "refresh", now + 1.hours)
    private var isLocked = true
    private var tries = 0
    private val store = object : SessionStore {
        override suspend fun read(): Session? {
            tries++
            if (isLocked) throw SessionLockedException()
            return saved
        }

        override suspend fun write(session: Session?) = Unit
    }
    private val account =
        Account(Supabase(Backend("https://quest.test", "public-key")), store, clock)

    @Test
    fun aLoginThatCouldNotBeReadIsFoundLater() = runTest {
        assertNull(account.session.first())
        isLocked = false
        now += 15.minutes
        assertEquals("me", account.session.first()?.userId)
    }

    @Test
    fun theUserIsNotAskedAgainAtOnce() = runTest {
        repeat(3) { account.session.first() }
        assertEquals(1, tries)
        now += 15.minutes
        account.session.first()
        assertEquals(2, tries)
    }
}
