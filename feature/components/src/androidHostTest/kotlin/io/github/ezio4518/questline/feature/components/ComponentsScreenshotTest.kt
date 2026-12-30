package io.github.ezio4518.questline.feature.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.ide.common.rendering.api.SessionParams
import io.github.ezio4518.questline.core.model.NoticeProblem
import io.github.ezio4518.questline.core.model.Outcome
import io.github.ezio4518.questline.core.rules.AppDay
import io.github.ezio4518.questline.core.words.ClassicWords
import io.github.ezio4518.questline.core.words.GenZWords
import io.github.ezio4518.questline.core.words.NoticeTexts
import io.github.ezio4518.questline.core.words.PanelTexts
import io.github.ezio4518.questline.core.words.Words
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import io.github.ezio4518.questline.feature.components.theme.Spacing
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import org.junit.Rule
import org.junit.Test

/** Every state of a row and of the quick-add form, compared with the saved pictures. */
class ComponentsScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_6A,
        renderingMode = SessionParams.RenderingMode.SHRINK
    )

    private fun shoot(
        words: Words = GenZWords,
        dark: Boolean = true,
        content: @Composable () -> Unit
    ) = paparazzi.snapshot {
        QuestlineTheme(dark = dark, words = words) {
            Surface(color = MaterialTheme.colorScheme.background) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.l),
                    verticalArrangement = Arrangement.spacedBy(Spacing.s)
                ) {
                    content()
                }
            }
        }
    }

    @Test
    fun rowsGenZ() = shoot { Rows() }

    @Test
    fun rowsWithLinks() = shoot {
        val withLink = row("Read https://example.com/pasta before lunch")
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            TaskRow(withLink, onAction = {})
            TaskRow(withLink.copy(outcome = Outcome.ON_TIME), onAction = {})
        }
    }

    @Test
    fun rowsClassic() = shoot(words = ClassicWords) { Rows() }

    @Test
    fun rowsLight() = shoot(dark = false) { Rows() }

    @Test
    fun aNoticeThatCanBeClosed() = shoot {
        Notice(
            text = NoticeTexts.problem(NoticeProblem.BLOCKED),
            icon = QuestlineIcons.Warning,
            modifier = Modifier.padding(horizontal = Spacing.l),
            onClose = {}
        )
    }

    @Test
    fun rowsForAKeyboard() {
        val cursor = RowCursor().apply { spot = sampleRows.spotOf(sampleRows[1].id) }
        shoot { CompositionLocalProvider(LocalRowCursor provides cursor) { Rows() } }
    }

    @Composable
    private fun Offer() = OfferCard(
        title = PanelTexts.OFFER,
        detail = PanelTexts.OFFER_DETAIL,
        accept = PanelTexts.TURN_ON,
        decline = PanelTexts.NOT_NOW,
        onAnswer = {}
    )

    @Test
    fun offer() = shoot { Offer() }

    @Test
    fun offerLight() = shoot(dark = false) { Offer() }

    @Composable
    private fun Form(text: String, notes: String? = null) {
        QuickAddForm(
            input = QuickAddInput(text, notes = notes),
            today = AppDay(LocalDate(2026, 12, 24), startsAt = LocalTime(4, 0)),
            onInputChange = {},
            onAdd = {},
            onCancel = {}
        )
    }

    @Test
    fun quickAddEmpty() = shoot { Form("") }

    @Test
    fun quickAddEmptyWithACopiedText() = shoot {
        val copied = object : Copied {
            override fun isThere() = true
            override fun read() = null
        }
        CompositionLocalProvider(LocalCopied provides copied) { Form("") }
    }

    @Test
    fun quickAddUnderstood() = shoot { Form("pay rent tmrw 9am 30m ! #personal") }

    @Test
    fun quickAddInTheNight() = shoot { Form("cab 3am tmrw") }

    @Test
    fun quickAddClassic() = shoot(words = ClassicWords) { Form("water plants every mon ?") }

    @Test
    fun quickAddShared() = shoot { Form("Best pasta", notes = "https://example.com/pasta") }

    @Test
    fun modelOffer() = shoot { ModelOffer(OfferStep.Offered(), onAnswer = {}) }

    @Test
    fun modelDownloading() = shoot { ModelOffer(OfferStep.Downloading(42), onAnswer = {}) }

    @Test
    fun modelFailed() = shoot { ModelOffer(OfferStep.Offered(hasFailed = true), onAnswer = {}) }

    @Test
    fun quickAddTooLong() = shoot { Form("a very long title ".repeat(9)) }
}
