package io.github.ezio4518.questline.feature.today

import io.github.ezio4518.questline.core.rules.Command
import io.github.ezio4518.questline.core.rules.Now
import io.github.ezio4518.questline.core.rules.RuleContext
import io.github.ezio4518.questline.core.rules.after
import io.github.ezio4518.questline.core.rules.decide

/** The sample day with the real rules on top. The clock stands still. */
internal class FakeToday(private val now: Now) {
    private var state = fakeState(now)
    private var lastId = 0

    val today: TodayState get() = todayState(state, sampleCalendar(now), now, NAME)

    fun send(command: Command) {
        val context = RuleContext(now) { "new-${++lastId}" }
        state = state.after(decide(state, command, context))
    }
}
