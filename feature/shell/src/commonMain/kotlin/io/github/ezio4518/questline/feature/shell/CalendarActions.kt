package io.github.ezio4518.questline.feature.shell

import io.github.ezio4518.questline.core.model.CalendarProblem
import io.github.ezio4518.questline.core.model.EventDay
import io.github.ezio4518.questline.core.model.EventLink

/** What needs the phone and not only the app. */
interface CalendarActions {
    /** Turns the calendar on, after the phone allowed it. */
    fun connect()

    fun fix(problem: CalendarProblem)

    /** Shows the event in the phone's calendar app. */
    fun open(event: EventLink)

    /**
     * The user said whether [day] becomes a task, so nobody asks about it again.
     *
     * @param asksNextTime whether the question comes again for the next day of the event.
     */
    fun answered(day: EventDay, asksNextTime: Boolean)

    /** Takes the answer back. */
    fun askAgain(day: EventDay)
}
