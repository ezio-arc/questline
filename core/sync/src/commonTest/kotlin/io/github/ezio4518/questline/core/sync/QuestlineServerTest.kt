package io.github.ezio4518.questline.core.sync

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class QuestlineServerTest {
    @Test
    fun aTryNeverReachesTheRealAccounts() {
        val real = questlineServer(isPublished = true)
        val debug = questlineServer(isPublished = false)

        assertNotEquals(real.url, debug.url)
        assertNotEquals(real.key, debug.key)
        assertNotEquals(nameOfSession(isPublished = true), nameOfSession(isPublished = false))
    }

    /** Every phone and Mac that is signed in has its login under this name. */
    @Test
    fun theLoginsOfTheUsersKeepTheirName() {
        assertEquals("session", nameOfSession(isPublished = true))
    }
}
