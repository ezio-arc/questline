package io.github.ezio4518.questline.core.testing

import io.github.ezio4518.questline.core.data.StopSource
import io.github.ezio4518.questline.core.data.Stoppable
import kotlinx.coroutines.flow.MutableStateFlow

class FakeStopSource : StopSource {
    override val stopped = MutableStateFlow(emptySet<Stoppable>())
    var isOnline = true
    var questions = 0
        private set

    /** What the answer to the next question changes. */
    var onRefresh: suspend () -> Unit = {}

    override suspend fun refresh(): Boolean {
        questions++
        onRefresh()
        return isOnline
    }
}
