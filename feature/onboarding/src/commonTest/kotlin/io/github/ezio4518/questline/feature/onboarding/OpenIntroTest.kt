package io.github.ezio4518.questline.feature.onboarding

import io.github.ezio4518.questline.core.model.AppSettings
import io.github.ezio4518.questline.core.model.CalendarSettings
import io.github.ezio4518.questline.core.model.Intro
import io.github.ezio4518.questline.core.testing.InMemorySettingsRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest

class OpenIntroTest {
    private suspend fun introAfter(before: AppSettings): Intro {
        val settings = InMemorySettingsRepository(before)
        settings.openIntroOnNewDevice()
        return settings.settings.value.intro
    }

    @Test
    fun aNewUserSeesThePages() = runTest {
        assertEquals(Intro.OPEN, introAfter(AppSettings()))
    }

    @Test
    fun aNewPhoneWithTheOldSettingsShowsThePagesToo() = runTest {
        val restored = AppSettings(calendar = CalendarSettings(isOffered = false))
        assertEquals(Intro.OPEN, introAfter(restored))
    }

    @Test
    fun theAnswerStays() = runTest {
        assertEquals(Intro.DONE, introAfter(AppSettings(intro = Intro.DONE)))
        assertEquals(Intro.OPEN, introAfter(AppSettings(intro = Intro.OPEN)))
    }
}
