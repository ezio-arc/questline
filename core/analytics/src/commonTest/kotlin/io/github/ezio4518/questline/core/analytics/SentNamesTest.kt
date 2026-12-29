package io.github.ezio4518.questline.core.analytics

import io.github.ezio4518.questline.core.data.Surface
import io.github.ezio4518.questline.core.model.IntroStep
import io.github.ezio4518.questline.core.model.NoticeKind
import io.github.ezio4518.questline.core.model.Outcome
import io.github.ezio4518.questline.core.model.PanelProblem
import io.github.ezio4518.questline.core.model.PhoneBrand
import io.github.ezio4518.questline.core.model.Ritual
import io.github.ezio4518.questline.core.model.Tier
import io.github.ezio4518.questline.core.model.WordingMode
import kotlin.enums.EnumEntries
import kotlin.test.Test
import kotlin.test.assertEquals

/** PostHog knows the values by these names. A new name would split the old numbers from the new. */
class SentNamesTest {
    private val names = mapOf<EnumEntries<*>, String>(
        Surface.entries to "app panel share notification sync",
        Tier.entries to "main side bonus",
        Outcome.entries to "early on_time late",
        WordingMode.entries to "gen_z classic",
        Ritual.entries to "lock_in wrap_up",
        IntroStep.entries to "welcome tiers panel notch pushes rhythm phone first_task",
        Permission.entries to "overlay notifications exact_alarm battery calendar install",
        PanelProblem.entries to "not_allowed stopped crashed start_refused paused",
        PhoneBrand.entries to "xiaomi oppo vivo samsung other",
        NoticeKind.entries to
            "reminder lock_in wrap_up final_boss event_soon calendar_broken panel_stopped"
    )

    private fun sent(value: Enum<*>): Any =
        AnalyticsEvent(EventName.TASK_CREATED) { put(Property.TIER, value) }
            .properties.getValue("tier")

    @Test
    fun noValueGetsAnotherName() {
        for ((values, expected) in names) {
            assertEquals(emptyList(), expected.split(" ") - values.map(::sent).toSet())
        }
    }
}
