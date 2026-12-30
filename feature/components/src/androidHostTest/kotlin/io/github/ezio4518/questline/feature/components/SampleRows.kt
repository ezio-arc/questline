package io.github.ezio4518.questline.feature.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import io.github.ezio4518.questline.core.model.Area
import io.github.ezio4518.questline.core.model.Outcome
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.model.Tier
import io.github.ezio4518.questline.feature.components.theme.Spacing
import kotlinx.datetime.LocalTime

internal fun row(title: String, tier: Tier = Tier.SIDE) = TaskRowState(TaskId(title), title, tier)

internal val sampleRows = listOf(
    row("Main", Tier.MAIN),
    row("Main with everything", Tier.MAIN).copy(
        pushCount = 2,
        overdue = true,
        reminderTime = LocalTime(9, 0),
        estimateMin = 90
    ),
    row("Side"),
    row("Pushed once").copy(pushCount = 1),
    row("Pushed for the third time", Tier.MAIN).copy(pushCount = 3, overdue = true),
    row("Bonus", Tier.BONUS),
    row("A title so long that even two lines are not enough for all of it, so it ends early"),
    row("Done early").copy(outcome = Outcome.EARLY, area = Area.WORK),
    row("Done on time", Tier.MAIN).copy(outcome = Outcome.ON_TIME),
    row("Done late").copy(outcome = Outcome.LATE, pushCount = 2)
)

@Composable
internal fun Rows() {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        for (row in sampleRows) TaskRow(row, onAction = {})
    }
}
