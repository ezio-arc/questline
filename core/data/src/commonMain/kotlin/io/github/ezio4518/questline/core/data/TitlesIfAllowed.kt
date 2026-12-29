package io.github.ezio4518.questline.core.data

import io.github.ezio4518.questline.core.rules.TitleModel
import io.github.ezio4518.questline.core.rules.TitleWriter
import kotlin.time.Clock
import kotlinx.coroutines.flow.first
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.todayIn

private const val DAYS_WITHOUT_OFFER = 30

/**
 * [writer], as far as the user allows it. It is for one that reports its use to its maker, so it
 * stays silent for a user who doesn't share the usage.
 */
class TitlesIfAllowed(
    private val writer: TitleWriter,
    private val settings: SettingsRepository,
    private val clock: Clock = Clock.System
) : TitleWriter {
    override suspend fun titleFor(message: String): String? =
        if (isAllowed()) writer.titleFor(message) else null

    override suspend fun model(): TitleModel {
        val model = if (isAllowed()) writer.model() else TitleModel.NONE
        return if (model == TitleModel.DOWNLOADABLE && wasRefused()) TitleModel.NONE else model
    }

    override suspend fun download(onProgress: (Int) -> Unit): Boolean =
        isAllowed() && writer.download(onProgress)

    override suspend fun refuse() {
        settings.update { it.copy(titleModelRefusedOn = today()) }
        writer.refuse()
    }

    private suspend fun isAllowed() = settings.settings.first().shareUsage

    private suspend fun wasRefused(): Boolean {
        val refusedOn = settings.settings.first().titleModelRefusedOn ?: return false
        return refusedOn.daysUntil(today()) in 0..<DAYS_WITHOUT_OFFER
    }

    private fun today(): LocalDate = clock.todayIn(TimeZone.currentSystemDefault())
}
