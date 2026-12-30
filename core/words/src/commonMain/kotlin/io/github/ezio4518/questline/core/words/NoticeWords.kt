package io.github.ezio4518.questline.core.words

import kotlinx.datetime.LocalTime

/** The headlines of notifications that follow the wording mode, like [Words]. */
interface NoticeWords {
    fun reminder(title: String, isLate: Boolean): String

    /** It stays on the screen until [start], so it can't count the minutes. */
    fun eventSoon(title: String, start: LocalTime, style: ClockStyle): String =
        "$title at ${start.text(style)}"

    /** What a notification about a task that needs a decision is called. */
    val finalBoss: String

    /** @param titles at least one. */
    fun finalBossLine(titles: List<String>): String
}

internal object GenZNoticeWords : NoticeWords {
    override fun reminder(title: String, isLate: Boolean): String =
        if (isLate) title else "$title, now."

    override val finalBoss = "Final Boss"

    override fun finalBossLine(titles: List<String>): String = if (titles.size == 1) {
        "“${titles.single()}” is the final boss. decide today."
    } else {
        "${titles.size} final bosses today. time to decide."
    }
}

internal object ClassicNoticeWords : NoticeWords {
    override fun reminder(title: String, isLate: Boolean): String = title

    override val finalBoss = "Needs a decision"

    override fun finalBossLine(titles: List<String>): String = if (titles.size == 1) {
        "Decide today what happens to “${titles.single()}”."
    } else {
        "Decide today what happens to ${titles.size} tasks."
    }
}
