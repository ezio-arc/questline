package io.github.ezio4518.questline.core.words

import io.github.ezio4518.questline.core.model.Tier
import kotlinx.datetime.LocalDate

/** `↻2 Ghosting it 👀 · now in Main Quest`. */
fun Words.wasPushed(count: Int, isPromoted: Boolean): String {
    val badge = "↻$count ${pushBadge(count)}"
    return if (isPromoted) "$badge · now in ${tier(Tier.MAIN)}" else badge
}

/** The same without the arrow and the emoji, which TalkBack would read by their names. */
fun Words.wasPushedAloud(count: Int, isPromoted: Boolean): String {
    val times = pushedTimes(count)
    return if (isPromoted) "$times, now in ${tier(Tier.MAIN)}" else times
}

/** `Pushed 3 times since Mon`. After a week the day alone could be any Monday. */
fun Words.pushedSince(count: Int, since: LocalDate?, today: LocalDate): String {
    val times = pushedTimes(count)
    return since?.let { "$times since ${it.shortSeenFrom(today)}" } ?: times
}
