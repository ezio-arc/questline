package io.github.ezio4518.questline.feature.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import io.github.ezio4518.questline.core.model.Settings
import io.github.ezio4518.questline.core.rules.Now
import io.github.ezio4518.questline.core.words.SettingsTexts
import io.github.ezio4518.questline.core.words.settings
import io.github.ezio4518.questline.core.words.text
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import kotlin.time.Clock
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone

private val CAPS = Settings.MIN_MAIN_QUEST_CAP..Settings.MAX_MAIN_QUEST_CAP

/** The times of the day that can be set. */
internal enum class DayTime { BOUNDARY, WAKE, SLEEP }

/** The times that the day is made of, and how much fits into its first tier. */
@Composable
fun DayRows(
    settings: Settings,
    onChange: ((Settings) -> Settings) -> Unit,
    modifier: Modifier = Modifier,
    clock: Clock = Clock.System
) {
    val words = QuestlineTheme.words
    val texts = remember(words) { words.settings }
    var editing by rememberSaveable { mutableStateOf<DayTime?>(null) }
    var asked by rememberSaveable { mutableStateOf<Int?>(null) }
    RowGroup(texts.day, modifier) {
        for (time in DayTime.entries) {
            ValueRow(
                title = texts.of(time),
                value = settings.of(time).text(QuestlineTheme.clock),
                onClick = { editing = time },
                detail = texts.dayBoundaryDetail.takeIf { time == DayTime.BOUNDARY }
            )
        }
        NumberRow(
            title = texts.mainCap,
            value = settings.mainQuestCap,
            range = CAPS,
            onStep = { step -> onChange { it.withCap(it.mainQuestCap + step) } },
            fewer = texts.fewer,
            more = texts.more,
            detail = texts.mainCapDetail
        )
    }
    editing?.let { time ->
        val close = {
            editing = null
            asked = null
        }
        val save = { picked: LocalTime ->
            close()
            onChange { it.with(time, picked) }
        }
        val now = Now(clock.now(), TimeZone.currentSystemDefault(), settings.dayBoundary)
        val picked = asked?.let(LocalTime::fromSecondOfDay)
        if (picked == null) {
            TimeDialog(
                title = texts.of(time),
                time = settings.of(time),
                onPick = {
                    val movesUser =
                        now.inAnotherDayWith(settings.with(time, it).dayBoundary) != null
                    if (movesUser) asked = it.toSecondOfDay() else save(it)
                },
                onDismiss = close,
                message = texts.dayBoundaryLimit.takeIf { time == DayTime.BOUNDARY }
            )
        } else {
            val then = now.copy(dayBoundary = settings.with(time, picked).dayBoundary)
            AnotherDayDialog(texts, now, then, onChange = { save(picked) }, onDismiss = close)
        }
    }
}

@Composable
private fun AnotherDayDialog(
    texts: SettingsTexts,
    now: Now,
    then: Now,
    onChange: () -> Unit,
    onDismiss: () -> Unit
) = AlertDialog(
    onDismissRequest = onDismiss,
    confirmButton = { TextButton(onClick = onChange) { Text(texts.change) } },
    dismissButton = {
        TextButton(onClick = onDismiss) { Text(QuestlineTheme.words.cancel) }
    },
    title = { Text(texts.anotherDay) },
    text = { Text(texts.anotherDay(now, then, QuestlineTheme.clock)) }
)

private fun SettingsTexts.of(time: DayTime) = when (time) {
    DayTime.BOUNDARY -> dayBoundary
    DayTime.WAKE -> wake
    DayTime.SLEEP -> sleep
}

private fun Settings.of(time: DayTime) = when (time) {
    DayTime.BOUNDARY -> dayBoundary
    DayTime.WAKE -> wake
    DayTime.SLEEP -> sleep
}

private fun Settings.withCap(cap: Int) = copy(mainQuestCap = cap.coerceIn(CAPS))

/** With the start of the day after the wake-up, the morning would still count as yesterday. */
internal fun Settings.with(time: DayTime, value: LocalTime) = when (time) {
    DayTime.BOUNDARY -> copy(dayBoundary = minOf(value, wake, Settings.LATEST_DAY_BOUNDARY))
    DayTime.WAKE -> copy(wake = value, dayBoundary = minOf(dayBoundary, value))
    DayTime.SLEEP -> copy(sleep = value)
}
