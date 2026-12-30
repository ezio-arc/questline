package io.github.ezio4518.questline.core.model

import kotlinx.datetime.LocalTime

/**
 * The settings that the rules read. The defaults are the ones in the product spec.
 *
 * @property dayBoundary when the next day starts. In the afternoon or evening, almost all of a day
 * would still count as the one before.
 */
data class Settings(
    val dayBoundary: LocalTime = LocalTime(hour = 4, minute = 0),
    val wake: LocalTime = LocalTime(hour = 7, minute = 0),
    val sleep: LocalTime = LocalTime(hour = 23, minute = 30),
    val mainQuestCap: Int = 5,
    val escalation: Boolean = true,
    val autoRollover: Boolean = true
) {
    init {
        require(dayBoundary <= LATEST_DAY_BOUNDARY) {
            "dayBoundary must not be after $LATEST_DAY_BOUNDARY, got $dayBoundary"
        }
        require(mainQuestCap in MIN_MAIN_QUEST_CAP..MAX_MAIN_QUEST_CAP) {
            "mainQuestCap must be $MIN_MAIN_QUEST_CAP to $MAX_MAIN_QUEST_CAP, got $mainQuestCap"
        }
    }

    companion object {
        /** Late enough for somebody who works at night. */
        val LATEST_DAY_BOUNDARY = LocalTime(hour = 12, minute = 0)
        const val MIN_MAIN_QUEST_CAP = 3
        const val MAX_MAIN_QUEST_CAP = 8
    }
}
