package io.github.ezio4518.questline.logging

import io.github.ezio4518.questline.core.data.Stoppable
import org.junit.Assert.assertEquals
import org.junit.Test

class PostHogStopsTest {
    @Test
    fun aFlagStopsAllVersionsOrOnlyTheOneItNames() {
        assertEquals(setOf(Stoppable.PANEL), stops("stop-panel"))
        assertEquals(setOf(Stoppable.SYNC), stops("stop-sync-7"))
        assertEquals(emptySet<Stoppable>(), stops("stop-sync-6", "stop-panel-70", "new-look"))
    }

    private fun stops(vararg flags: String) = stopsFor(build = 7) { it in flags }
}
