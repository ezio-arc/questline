package io.github.ezio4518.questline.feature.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.ezio4518.questline.core.data.CalendarState
import io.github.ezio4518.questline.core.model.CalendarId
import io.github.ezio4518.questline.core.model.CalendarProblem
import io.github.ezio4518.questline.core.model.CalendarSettings
import io.github.ezio4518.questline.core.model.CalendarSnapshot
import io.github.ezio4518.questline.core.words.CalendarTexts
import io.github.ezio4518.questline.feature.components.CalendarNotice
import io.github.ezio4518.questline.feature.components.RowGroup
import io.github.ezio4518.questline.feature.components.SwitchRow
import io.github.ezio4518.questline.feature.components.theme.Spacing

/**
 * The switch of the calendar, and below it the calendars of the phone.
 *
 * @param onConnect asks the phone first, and the switch follows the answer.
 */
@Composable
internal fun CalendarRows(
    isOn: Boolean,
    calendar: CalendarState,
    onChange: OnChange,
    onConnect: () -> Unit,
    onFix: (CalendarProblem) -> Unit
) {
    RowGroup(CalendarTexts.TITLE) {
        SwitchRow(
            title = CalendarTexts.SHOW,
            checked = isOn,
            onCheckedChange = { on ->
                if (on) {
                    onConnect()
                } else {
                    onChange { it.copy(calendar = it.calendar.answered(isOn = false)) }
                }
            },
            detail = CalendarTexts.DETAIL
        )
        val snapshot = calendar.snapshot
        if (isOn && snapshot is CalendarSnapshot.Broken) {
            CalendarNotice(
                problem = snapshot.problem,
                onClick = { onFix(snapshot.problem) },
                modifier = Modifier.padding(Spacing.l)
            )
        }
        if (isOn) Calendars(calendar, onChange)
    }
}

@Composable
private fun Calendars(calendar: CalendarState, onChange: OnChange) {
    for (info in calendar.calendars) {
        SwitchRow(
            title = info.name,
            checked = info.id in calendar.chosen,
            onCheckedChange = { on ->
                onChange { it.copy(calendar = it.calendar.turn(info.id, on, calendar)) }
            },
            detail = info.account.takeIf { it != info.name }
        )
    }
}

/** The user can tap again before the screen shows the last tap, so the stored choice comes first. */
internal fun CalendarSettings.turn(
    id: CalendarId,
    isOn: Boolean,
    calendar: CalendarState
): CalendarSettings {
    val known = calendar.calendars.map { it.id }.toSet()
    val picked = chosen.orEmpty().intersect(known).ifEmpty { calendar.chosen }
    return choose(if (isOn) picked + id else picked - id)
}
