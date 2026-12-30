package io.github.ezio4518.questline.core.words

import io.github.ezio4518.questline.core.model.Area
import io.github.ezio4518.questline.core.model.PushEvent
import io.github.ezio4518.questline.core.model.Task
import kotlinx.datetime.LocalDate

/** The texts of the screen with all of one task. They are plain, and the same in every wording. */
object DetailsTexts {
    const val TITLE = "Title"
    const val EDIT_TITLE = "Edit title"
    const val DETAILS = "Details"
    const val PLANNED = "Planned for"
    const val DUE_DATE = "Due date"
    const val REMINDER = "Reminder"
    const val ESTIMATE = "Estimate"
    const val REPEAT = "Repeat"
    const val AREA = "Area"
    const val NONE = "None"
    const val COUNT_IS_GONE = "The push count starts again"
    const val NEEDS_DAY = "Needs a day first"
    const val NOTES = "Notes"
    const val ADD_NOTES = "Add notes"
    const val EDIT_NOTES = "Edit notes"
    const val NOTES_TOO_LONG = "Notes can have ${Task.MAX_NOTES_LENGTH} characters at most"
    const val CHECKLIST = "Checklist"
    const val ADD_STEP = "Add a step"
    const val PUSH_HISTORY = "Push history"
}

/** The same in every wording. */
val Area.text: String
    get() = when (this) {
        Area.WORK -> "Work"
        Area.PERSONAL -> "Personal"
    }

/** For a list that shows only this area and has no task of it. */
val Area.emptyText: String get() = "Nothing tagged $text"

/** `Pushed from Mon 21 Dec`, or `Not finished on Mon 21 Dec` when the day did it. */
fun PushEvent.text(today: LocalDate): String {
    val from = fromDate.inSentence(today)
    return if (auto) "Not finished on $from" else "Pushed from $from"
}
