package io.github.ezio4518.questline.core.model

/**
 * What the phone does to the notifications of the app.
 *
 * @property isKnown false until the first look at the phone.
 * @property isExact whether an alarm rings on the minute. Without it, Android may take its time.
 * @property knowsLate whether the user has seen that reminders can be late.
 */
data class NoticeHealth(
    val isAllowed: Boolean = true,
    val isExact: Boolean = true,
    val knowsLate: Boolean = false,
    val isKnown: Boolean = true
) {
    /** What to tell a user who has a reminder, or null. */
    val problem: NoticeProblem?
        get() = when {
            !isAllowed -> NoticeProblem.BLOCKED
            !isExact && !knowsLate -> NoticeProblem.LATE
            else -> null
        }
}

enum class NoticeProblem { BLOCKED, LATE }
