package io.github.ezio4518.questline.feature.components

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.ezio4518.questline.core.rules.CopiedMessage
import io.github.ezio4518.questline.core.rules.TitleModel
import io.github.ezio4518.questline.core.rules.TitleWriter
import io.github.ezio4518.questline.core.rules.betterTitle
import kotlinx.coroutines.channels.Channel

/** What the form says about the model that writes titles. */
internal sealed interface OfferStep {
    /** @property hasFailed the user wanted it once, and it didn't come. */
    data class Offered(val hasFailed: Boolean = false) : OfferStep

    /** @property percent null while nobody knows. */
    data class Downloading(val percent: Int? = null) : OfferStep
}

/** The way from a copied message to its better title, with the download of the model in between. */
@Stable
internal class TitleOffer(private val writer: TitleWriter) {
    /** Null when there is nothing to say. */
    var step by mutableStateOf<OfferStep?>(null)
        private set

    private val answers = Channel<Boolean>(Channel.CONFLATED)

    fun answer(isWanted: Boolean) {
        answers.trySend(isWanted)
    }

    /** @return null when the title of the rules stays. */
    suspend fun titleFor(message: CopiedMessage): CopiedMessage? {
        writer.betterTitle(message)?.let { return it }
        val hasModel = when (writer.model()) {
            TitleModel.DOWNLOADABLE -> askAndDownload(OfferStep.Offered())
            TitleModel.DOWNLOADING -> download() ||
                askAndDownload(OfferStep.Offered(hasFailed = true))
            TitleModel.NONE, TitleModel.READY -> false
        }
        step = null
        return if (hasModel) writer.betterTitle(message) else null
    }

    /** @return whether the model is there. The user can say no, or try again and again. */
    private suspend fun askAndDownload(first: OfferStep): Boolean {
        step = first
        while (answers.receive()) {
            if (download()) return true
            step = OfferStep.Offered(hasFailed = true)
        }
        writer.refuse()
        return false
    }

    private suspend fun download(): Boolean {
        step = OfferStep.Downloading()
        return writer.download { step = OfferStep.Downloading(it) }
    }
}
