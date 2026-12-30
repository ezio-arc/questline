package io.github.ezio4518.questline.system

import io.github.ezio4518.questline.core.sync.SyncOutcome
import io.github.ezio4518.questline.core.sync.SyncProblem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncWorkTest {
    @Test
    fun onlyWhatCanPassByItselfIsTriedAgain() {
        val retried = SyncProblem.entries.filter { SyncOutcome.Failed(it).isWorthARetry(0) }
        assertEquals(setOf(SyncProblem.OFFLINE, SyncProblem.OTHER), retried.toSet())
    }

    @Test
    fun theTriesEnd() {
        val offline = SyncOutcome.Failed(SyncProblem.OFFLINE)
        assertTrue(offline.isWorthARetry(4))
        assertFalse(offline.isWorthARetry(5))
    }
}
