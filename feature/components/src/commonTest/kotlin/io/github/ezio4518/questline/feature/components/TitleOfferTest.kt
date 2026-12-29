package io.github.ezio4518.questline.feature.components

import io.github.ezio4518.questline.core.rules.CopiedMessage
import io.github.ezio4518.questline.core.rules.TitleModel
import io.github.ezio4518.questline.core.rules.TitleWriter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private class FakeWriter(var status: TitleModel) : TitleWriter {
    var download = CompletableDeferred<Boolean>()
    var onProgress: (Int) -> Unit = {}
    var isRefused = false

    override suspend fun titleFor(message: String) =
        "Fix the export".takeIf { status == TitleModel.READY }

    override suspend fun model() = status

    override suspend fun download(onProgress: (Int) -> Unit): Boolean {
        this.onProgress = onProgress
        return download.await().also { if (it) status = TitleModel.READY }
    }

    override suspend fun refuse() {
        isRefused = true
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class TitleOfferTest {
    private val message =
        CopiedMessage("Hi", notes = "Hi, the export is broken", isTitledByRules = true)

    private fun TestScope.start(offer: TitleOffer) =
        async { offer.titleFor(message)?.title }.also { runCurrent() }

    @Test
    fun aModelThatIsThereAnswersAtOnce() = runTest {
        val offer = TitleOffer(FakeWriter(TitleModel.READY))
        assertEquals("Fix the export", offer.titleFor(message)?.title)
        assertNull(offer.step)
    }

    @Test
    fun withoutAModelNothingIsSaid() = runTest {
        val offer = TitleOffer(FakeWriter(TitleModel.NONE))
        assertNull(offer.titleFor(message))
        assertNull(offer.step)
    }

    @Test
    fun theTitleComesAfterTheDownload() = runTest {
        val writer = FakeWriter(TitleModel.DOWNLOADABLE)
        val offer = TitleOffer(writer)
        val title = start(offer)
        assertEquals(OfferStep.Offered(), offer.step)

        offer.answer(isWanted = true)
        runCurrent()
        assertEquals(OfferStep.Downloading(), offer.step)
        writer.onProgress(40)
        assertEquals(OfferStep.Downloading(40), offer.step)

        writer.download.complete(true)
        assertEquals("Fix the export", title.await())
        assertNull(offer.step)
        assertFalse(writer.isRefused)
    }

    @Test
    fun aFailedDownloadIsOfferedAgain() = runTest {
        val writer = FakeWriter(TitleModel.DOWNLOADABLE)
        val offer = TitleOffer(writer)
        val title = start(offer)
        offer.answer(isWanted = true)
        writer.download.complete(false)
        runCurrent()
        assertEquals(OfferStep.Offered(hasFailed = true), offer.step)

        writer.download = CompletableDeferred(true)
        offer.answer(isWanted = true)
        assertEquals("Fix the export", title.await())
    }

    @Test
    fun aNoIsRememberedAndEndsTheOffer() = runTest {
        val writer = FakeWriter(TitleModel.DOWNLOADABLE)
        val offer = TitleOffer(writer)
        val title = start(offer)
        offer.answer(isWanted = false)
        assertNull(title.await())
        assertNull(offer.step)
        assertTrue(writer.isRefused)
    }

    @Test
    fun aDownloadThatRunsAlreadyIsShown() = runTest {
        val writer = FakeWriter(TitleModel.DOWNLOADING)
        val offer = TitleOffer(writer)
        val title = start(offer)
        assertEquals(OfferStep.Downloading(), offer.step)
        writer.download.complete(true)
        assertEquals("Fix the export", title.await())
    }
}
