package io.github.ezio4518.questline.core.analytics

import io.github.ezio4518.questline.core.model.AppSettings
import io.github.ezio4518.questline.core.testing.FakeClock
import io.github.ezio4518.questline.core.testing.InMemorySettingsRepository
import io.github.ezio4518.questline.core.testing.InMemoryTaskRepository
import io.github.ezio4518.questline.core.testing.testQuests
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class PermissionAnswersTest {
    private fun tracked(use: PermissionAnswers.() -> Unit): List<String> {
        val tracked = mutableListOf<String>()
        runTest {
            val clock = FakeClock(Instant.parse("2026-12-24T10:00:00Z"))
            val settings = InMemorySettingsRepository(AppSettings(shareUsage = true))
            val quests =
                testQuests(InMemoryTaskRepository(), backgroundScope, clock, settings = settings)
            val tracker = AnalyticsTracker(quests, settings) { tracked += it.toString() }
            PermissionAnswers(tracker, backgroundScope).use()
            runCurrent()
        }
        return tracked
    }

    @Test
    fun theAnswerIsWhatTheAppFindsWhenItIsBack() {
        val tracked = tracked {
            asked(Permission.OVERLAY)
            found(Permission.OVERLAY, isGranted = false)
            appLeft()
            found(Permission.OVERLAY, isGranted = true)
            found(Permission.OVERLAY, isGranted = true)
        }

        assertEquals(
            listOf(
                "permission_asked {permission=overlay}",
                "permission_result {permission=overlay, granted=true}"
            ),
            tracked
        )
    }

    @Test
    fun aNoCountsToo() {
        val tracked = tracked {
            asked(Permission.EXACT_ALARM)
            appLeft()
            found(Permission.EXACT_ALARM, isGranted = false)
        }

        assertEquals("permission_result {permission=exact_alarm, granted=false}", tracked.last())
    }

    @Test
    fun aLookWithoutAQuestionIsNoAnswer() {
        val tracked = tracked {
            appLeft()
            found(Permission.BATTERY, isGranted = false)
        }

        assertEquals(emptyList(), tracked)
    }

    @Test
    fun whoeverGetsLostOnAScreenOfThePhoneIsCountedAsAsked() {
        val tracked = tracked {
            asked(Permission.OVERLAY)
            appLeft()
        }

        assertEquals(listOf("permission_asked {permission=overlay}"), tracked)
    }

    @Test
    fun aQuestionAboveTheAppIsCountedWithItsAnswer() {
        val tracked = tracked {
            decided(Permission.CALENDAR, isGranted = false)
            closed(Permission.CALENDAR)
        }

        assertEquals(
            listOf(
                "permission_asked {permission=calendar}",
                "permission_result {permission=calendar, granted=false}",
                "permission_asked {permission=calendar}"
            ),
            tracked
        )
    }
}
