package io.github.ezio4518.questline.feature.today

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import io.github.ezio4518.questline.core.model.Area
import io.github.ezio4518.questline.core.rules.QuickAdd
import io.github.ezio4518.questline.feature.components.TaskAction

/** The area of which the user wants to see the tasks. Null shows all of them. */
@Stable
class AreaChoice(area: Area? = null) {
    var area by mutableStateOf(area)

    /** Goes back to all tasks when [new] would be hidden from the user who just added it. */
    fun showsToo(new: QuickAdd) {
        if (new.area != area) area = null
    }

    companion object {
        val Saver: Saver<AreaChoice, String> =
            Saver(save = { it.area?.name }, restore = { AreaChoice(Area.valueOf(it)) })
    }
}

/** The area to show of [today]. An empty day has no filter, and the choice ends with it. */
@Composable
fun AreaChoice.shownOn(today: TodayState?): Area? {
    val isOver = today?.isEmpty == true
    LaunchedEffect(isOver) { if (isOver) area = null }
    return area
}

/**
 * What [action] means for the whole day while only [area] is shown. The top is above the first task
 * that is shown, and not above the hidden ones before it.
 */
fun TodayState.withHidden(action: TaskAction, area: Area?): TaskAction {
    if (area == null || action !is TaskAction.Move || action.below != null) return action
    val tasks = tiers.first { it.key == action.tier }.tasks.filter { it.id != action.id }
    val firstShown = tasks.indexOfFirst { it.area == area }
    return action.copy(below = tasks.getOrNull(firstShown - 1)?.id)
}
