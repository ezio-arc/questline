package io.github.ezio4518.questline.feature.rituals

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.ezio4518.questline.core.data.Quests
import io.github.ezio4518.questline.core.model.Ritual
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

private const val OPEN = "open"
private const val DAY = "day"

/**
 * Which ritual lies above the tabs. A notification can open one too. It belongs to the day on which
 * it was opened, and closes with it: at its end, it would count for the next day.
 */
class OpenRitual(private val saved: SavedStateHandle, private val quests: Quests) : ViewModel() {
    val ritual: StateFlow<Ritual?> = saved.getStateFlow(OPEN, null)

    private val isOver: Flow<Boolean> =
        combine(quests.days(), saved.getStateFlow<String?>(DAY, null)) { today, day ->
            day != null && LocalDate.parse(day) < today
        }

    init {
        viewModelScope.launch { isOver.collect { if (it) close() } }
    }

    fun show(ritual: Ritual) {
        saved[DAY] = null
        saved[OPEN] = ritual
        viewModelScope.launch { saved[DAY] = quests.today().toString() }
    }

    fun close() {
        saved[OPEN] = null
        saved[DAY] = null
    }
}

internal fun Quests.days(): Flow<LocalDate> = snapshots.map { it.now.today }.distinctUntilChanged()
