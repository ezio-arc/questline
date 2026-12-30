package io.github.ezio4518.questline.core.data

import io.github.ezio4518.questline.core.model.AppSettings
import io.github.ezio4518.questline.core.rules.TitleModel
import io.github.ezio4518.questline.core.rules.TitleWriter
import io.github.ezio4518.questline.core.testing.InMemorySettingsRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest

private class CountedWriter(var status: TitleModel) : TitleWriter {
    var uses = 0

    override suspend fun titleFor(message: String): String = "Title".also { uses++ }

    override suspend fun model(): TitleModel = status.also { uses++ }

    override suspend fun download(onProgress: (Int) -> Unit): Boolean = true.also { uses++ }

    override suspend fun refuse() = Unit
}

class TitlesIfAllowedTest {
    private var now = Instant.parse("2026-12-24T10:00:00Z")
    private val clock = object : Clock {
        override fun now() = now
    }
    private val settings = InMemorySettingsRepository(AppSettings(shareUsage = true))
    private val writer = CountedWriter(TitleModel.DOWNLOADABLE)
    private val titles = TitlesIfAllowed(writer, settings, clock)

    @Test
    fun theModelIsLeftAloneWithoutTheUsage() = runTest {
        settings.settings.value = AppSettings(shareUsage = false)
        assertNull(titles.titleFor("Hi"))
        assertEquals(TitleModel.NONE, titles.model())
        assertFalse(titles.download {})
        assertEquals(0, writer.uses)

        settings.settings.value = AppSettings(shareUsage = true)
        assertEquals("Title", titles.titleFor("Hi"))
        assertTrue(titles.download {})
    }

    @Test
    fun aRefusedModelIsOfferedAgainAfterAMonth() = runTest {
        assertEquals(TitleModel.DOWNLOADABLE, titles.model())
        titles.refuse()
        assertEquals(TitleModel.NONE, titles.model())
        now += 29.days
        assertEquals(TitleModel.NONE, titles.model())
        now += 1.days
        assertEquals(TitleModel.DOWNLOADABLE, titles.model())
    }

    @Test
    fun aModelThatIsThereAnywayIsUsedAfterANo() = runTest {
        titles.refuse()
        for (status in listOf(TitleModel.READY, TitleModel.DOWNLOADING)) {
            writer.status = status
            assertEquals(status, titles.model())
        }
    }
}
