package io.github.ezio4518.questline

import io.github.ezio4518.questline.core.model.AppSettings
import io.github.ezio4518.questline.core.model.Intro
import io.github.ezio4518.questline.core.testing.InMemorySettingsRepository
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
        val look = FirstLook(settings, backgroundScope)
        val seen = mutableListOf<Intro>()
        backgroundScope.launch { look.settings.filterNotNull().collect { seen += it.intro } }
        runCurrent()

        assertEquals(listOf(Intro.OPEN), seen)
        assertEquals(Intro.OPEN, look.settings.first()?.intro)
    }

    @Test
    fun aFullDiskDoesNotKeepTheAppEmpty() = runTest {
        settings.isFull = true
        val look = FirstLook(settings, backgroundScope)

        assertEquals(Intro.UNKNOWN, look.settings.filterNotNull().first().intro)
    }
}
