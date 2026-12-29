package io.github.ezio4518.questline.feature.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.ezio4518.questline.core.data.CommandResult
import io.github.ezio4518.questline.core.data.Quests
import io.github.ezio4518.questline.core.data.Surface
import io.github.ezio4518.questline.core.model.CalendarSnapshot
import io.github.ezio4518.questline.core.rules.Command
import io.github.ezio4518.questline.core.rules.QuickAdd
import io.github.ezio4518.questline.core.rules.toNewTask
import io.github.ezio4518.questline.feature.components.asScreenState
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch

/** Holds what Today shows. It outlives a turn of the phone, and the screen only draws it. */
class TodayViewModel(
    private val quests: Quests,
    calendar: Flow<CalendarSnapshot>,
    private val surface: Surface,
    worker: CoroutineDispatcher = Dispatchers.Default
) : ViewModel() {
    val state: StateFlow<TodayState?> =
        combine(quests.snapshots, calendar.onceRead()) { (state, now), calendar ->
            todayState(state, calendar, now, name = null)
        }.asScreenState(viewModelScope, worker)

    /** @param onFail nothing was saved, so what the user typed is still needed. */
    fun add(typed: QuickAdd, onFail: () -> Unit = {}) {
        viewModelScope.launch {
            val result = quests.send(Command.Add(typed.toNewTask()), surface)
            if (result is CommandResult.Failed) onFail()
        }
    }
}

private val FIRST_READ = 300.milliseconds

/** Gives the first read a moment. Its events would push the list down under the finger. */
@OptIn(ExperimentalCoroutinesApi::class)
private fun Flow<CalendarSnapshot>.onceRead(): Flow<CalendarSnapshot> = transformLatest {
    if (it is CalendarSnapshot.Reading) delay(FIRST_READ)
    emit(it)
}
