package io.github.ezio4518.questline.feature.panel

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import io.github.ezio4518.questline.core.model.Area
import io.github.ezio4518.questline.core.model.EventLink
import io.github.ezio4518.questline.core.rules.QuickAdd
import io.github.ezio4518.questline.core.words.PanelTexts
import io.github.ezio4518.questline.core.words.countdownText
import io.github.ezio4518.questline.core.words.longText
import io.github.ezio4518.questline.feature.components.LocalRowCursor
import io.github.ezio4518.questline.feature.components.ProgressRing
import io.github.ezio4518.questline.feature.components.QuestlineIcons
import io.github.ezio4518.questline.feature.components.QuickAddBar
import io.github.ezio4518.questline.feature.components.QuickAddInput
import io.github.ezio4518.questline.feature.components.RowCursor
import io.github.ezio4518.questline.feature.components.SmallRing
import io.github.ezio4518.questline.feature.components.TaskAction
import io.github.ezio4518.questline.feature.components.UpNextChip
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import io.github.ezio4518.questline.feature.components.theme.Spacing
import io.github.ezio4518.questline.feature.components.theme.brandColorScheme
import io.github.ezio4518.questline.feature.prompts.Prompt
import io.github.ezio4518.questline.feature.prompts.PromptAnswer
import io.github.ezio4518.questline.feature.today.TodayState

private val SIDE_WIDTH = 248.dp

/** The ears are gone after this part of the way, and the day comes in after the next one. */
private const val EARS_GONE = 0.25f
private const val DAY_COMES = 0.4f

/** What is seen beside the closed notch. */
@Immutable
data class Ears(val done: Int, val total: Int, val countdown: String?)

/** Null when there is nothing to say, so that the notch looks like any other. */
fun TodayState.ears(): Ears? {
    val countdown = upNext?.let { countdownText(it.untilStart) }
    return Ears(mainDone, mainTotal, countdown).takeIf { mainTotal > 0 || countdown != null }
}

/**
 * The day out of the notch of a Mac. It fills a window of the size [NOTCH_PANEL] at the top of the
 * screen, and everything around the panel stays clear.
 *
 * @param openness the same as in [PanelScreen].
 * @param ears null to show nothing beside the closed notch.
 */
@Composable
fun NotchScreen(
    openness: () -> Float,
    place: NotchPlace,
    ears: Ears?,
    today: TodayState?,
    prompt: Prompt?,
    draft: QuickAddInput?,
    onAnswer: (PromptAnswer) -> Unit,
    onDraftChange: (QuickAddInput?) -> Unit,
    onAdd: (QuickAdd) -> Unit,
    onAction: (TaskAction) -> Unit,
    onAppOpen: () -> Unit,
    onEventOpen: (EventLink) -> Unit,
    modifier: Modifier = Modifier,
    messageBar: @Composable () -> Unit = {}
) {
    Box(modifier.fillMaxSize().shapedBy(place, ears, openness)) {
        if (ears != null && place.notch != null) {
            EarsRow(ears, place.notch, Modifier.align(Alignment.TopCenter).fadedOut(openness))
        }
        var chosenArea by rememberSaveable { mutableStateOf<Area?>(null) }
        val area = chosenArea.takeIf { today?.isEmpty == false }
        val cursor = remember { RowCursor() }
        CompositionLocalProvider(LocalRowCursor provides cursor) {
            Box(Modifier.fillMaxSize().fadedIn(openness)) {
                if (today != null) {
                    Day(today, area, { chosenArea = it }, place, onAction, onEventOpen) {
                        messageBar()
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            QuickAddBar(
                                onClick = { onDraftChange(QuickAddInput(area = area)) },
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = onAppOpen) {
                                Icon(QuestlineIcons.OpenApp, PanelTexts.OPEN_APP)
                            }
                        }
                    }
                    val isFree = draft == null && prompt == null
                    LaunchedEffect(isFree) { if (isFree) cursor.listen() else cursor.pause() }
                    if (draft != null) {
                        PanelQuickAdd(
                            draft,
                            today.date,
                            onDraftChange,
                            onAdd,
                            onLeave = { onDraftChange(null) },
                            takesKeyboard = true,
                            Modifier.inside(place)
                        )
                    }
                }
                if (prompt != null) PanelPrompt(prompt, onAnswer, Modifier.inside(place))
            }
        }
    }
}

/** The colours for [NotchScreen]. It is black in every theme, because the notch is. */
@Composable
fun NotchTheme(content: @Composable () -> Unit) {
    val colors = brandColorScheme(dark = true).copy(background = Color.Black)
    QuestlineTheme(dark = true, colorScheme = colors, words = QuestlineTheme.words) {
        CompositionLocalProvider(
            LocalContentColor provides colors.onBackground,
            content = content
        )
    }
}

private fun Modifier.shapedBy(place: NotchPlace, ears: Ears?, openness: () -> Float): Modifier {
    val closed = when (val notch = place.notch) {
        null -> NOTCH_PANEL
        else -> DpSize(notch.width + if (ears == null) 0.dp else NOTCH_EAR * 2, notch.height)
    }
    return graphicsLayer {
        val open = openness()
        // The notch is always there. A card, or a panel that may not grow, comes in by fading.
        alpha = if (place.notch == null) open else 1f
        clip = true
        shape = NotchShape(
            closed = closed,
            hangs = place.notch != null,
            openness = if (place.reducesMotion && open > 0f) 1f else open
        )
    }.background(Color.Black)
}

private fun Modifier.fadedOut(openness: () -> Float) =
    graphicsLayer { alpha = (1f - openness() / EARS_GONE).coerceIn(0f, 1f) }

private fun Modifier.fadedIn(openness: () -> Float) =
    graphicsLayer { alpha = ((openness() - DAY_COMES) / (1f - DAY_COMES)).coerceIn(0f, 1f) }

/** Keeps a sheet away from the round shoulders and from the notch itself. */
private fun Modifier.inside(place: NotchPlace) =
    padding(top = place.top, start = place.side, end = place.side)

private val NotchPlace.top: Dp get() = notch?.height ?: Spacing.s

private val NotchPlace.side: Dp get() = if (notch == null) Spacing.s else SHOULDER

@Composable
private fun EarsRow(ears: Ears, notch: DpSize, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .size(notch.width + NOTCH_EAR * 2, notch.height)
            .padding(horizontal = Spacing.l),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (ears.total > 0) {
            SmallRing(ears.done, ears.total)
            Spacer(Modifier.width(Spacing.s))
            Text("${ears.done}/${ears.total}", style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.weight(1f))
        ears.countdown?.let {
            Text(
                text = it,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

/** The day itself on the left, near the way of the pointer, and its tasks on the right. */
@Composable
private fun Day(
    today: TodayState,
    area: Area?,
    onAreaChoose: (Area?) -> Unit,
    place: NotchPlace,
    onAction: (TaskAction) -> Unit,
    onEventOpen: (EventLink) -> Unit,
    bottom: @Composable () -> Unit
) {
    Row(
        modifier = Modifier
            .inside(place)
            .fillMaxSize()
            .padding(start = Spacing.m, end = Spacing.m),
        horizontalArrangement = Arrangement.spacedBy(Spacing.l)
    ) {
        Column(
            modifier = Modifier
                .width(SIDE_WIDTH)
                .fillMaxHeight()
                .padding(top = Spacing.m, bottom = Spacing.l),
            verticalArrangement = Arrangement.spacedBy(Spacing.m)
        ) {
            Header(today)
            today.upNext?.let { UpNextChip(it, onEventOpen) }
            Spacer(Modifier.weight(1f))
            bottom()
        }
        DayList(
            today = today,
            area = area,
            onAreaChoose = onAreaChoose,
            onAction = onAction,
            contentPadding = PaddingValues(bottom = Spacing.l),
            modifier = Modifier.weight(1f).fillMaxHeight()
        )
    }
}

@Composable
private fun Header(today: TodayState) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (today.mainTotal > 0) ProgressRing(today.mainDone, today.mainTotal)
        Column {
            Text(
                text = today.date.longText(),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium
            )
            today.streak?.let {
                Text(
                    text = QuestlineTheme.words.streak(it),
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}
