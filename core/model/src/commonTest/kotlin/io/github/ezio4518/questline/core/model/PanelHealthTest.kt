package io.github.ezio4518.questline.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PanelHealthTest {
    private val on = PanelSettings(isOn = true)

    @Test
    fun aPanelThatIsOffHasNoProblem() {
        val health = PanelHealth(isAllowed = false, wasStopped = true)
        assertEquals(null, health.problem(PanelSettings(isOn = false)))
        assertEquals(PanelProblem.NOT_ALLOWED, health.problem(on))
        assertEquals(PanelProblem.STOPPED, health.copy(isAllowed = true).problem(on))
        assertEquals(PanelProblem.PAUSED, health.copy(isPaused = true).problem(on))
        assertEquals(null, PanelHealth().problem(on))
    }

    @Test
    fun theStepsStayAfterTheUserWentToTheSettings() {
        assertFalse(PanelHealth().needsSteps)
        assertTrue(PanelHealth(isSpared = false).needsSteps)
        assertTrue(PanelHealth(wasStopped = true).needsSteps)
        assertTrue(PanelHealth(isBeingFixed = true).needsSteps)
    }

    @Test
    fun theBrandIsKnownByItsMaker() {
        assertEquals(PhoneBrand.XIAOMI, PhoneBrand.of("Redmi"))
        assertEquals(PhoneBrand.OPPO, PhoneBrand.of("OnePlus"))
        assertEquals(PhoneBrand.OTHER, PhoneBrand.of("Google"))
    }
}
