package io.github.ezio4518.questline

import io.github.ezio4518.questline.core.model.AppSettings
import io.github.ezio4518.questline.core.model.Intro
import io.github.ezio4518.questline.core.testing.FakeClock
import io.github.ezio4518.questline.core.testing.InMemorySettingsRepository
import io.github.ezio4518.questline.core.testing.InMemoryTaskRepository
import io.github.ezio4518.questline.core.testing.testQuests
import kotlin.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FirstLookTest {
    private val settings = InMemorySettingsRepository(AppSettings(intro = Intro.UNKNOWN))

    @Test
    fun aNewUserNeverSeesTodayBeforeTheIntro() = runTest {
        val quests = testQuests(
            InMemoryTaskRepository(),
            backgroundScope,
            FakeClock(Instant.parse("2026-12-24T10:00:00Z")),
            settings = settings
        )
        val look = FirstLook(settings, quests, backgroundScope)
        val seen = mutableListOf<Intro>()
        backgroundScope.launch { look.settings.filterNotNull().collect { seen += it.intro } }
        runCurrent()

        assertEquals(listOf(Intro.OPEN), seen)
        assertEquals(Intro.OPEN, look.settings.first()?.intro)
    }

    @Test
    fun aFullDiskDoesNotKeepTheAppEmpty() = runTest {
        settings.isFull = true
        val quests = testQuests(
            InMemoryTaskRepository(),
            backgroundScope,
            FakeClock(Instant.parse("2026-12-24T10:00:00Z")),
            settings = settings
        )
        val look = FirstLook(settings, quests, backgroundScope)

        assertEquals(Intro.UNKNOWN, look.settings.filterNotNull().first().intro)
    }
}
