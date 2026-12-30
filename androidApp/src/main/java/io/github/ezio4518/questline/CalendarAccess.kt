package io.github.ezio4518.questline

import android.Manifest.permission.READ_CALENDAR
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import io.github.ezio4518.questline.core.analytics.Permission
import io.github.ezio4518.questline.core.analytics.PermissionAnswers
import io.github.ezio4518.questline.core.data.CalendarFeed
import io.github.ezio4518.questline.core.data.SettingsRepository
import io.github.ezio4518.questline.core.model.CalendarProblem
import io.github.ezio4518.questline.core.model.CalendarSettings
import io.github.ezio4518.questline.core.model.EventDay
import io.github.ezio4518.questline.core.model.EventLink
import io.github.ezio4518.questline.feature.shell.CalendarActions
import io.github.ezio4518.questline.system.accountsIntent
import io.github.ezio4518.questline.system.appSettingsIntent
import io.github.ezio4518.questline.system.eventIntent
import io.github.ezio4518.questline.system.mayReadCalendar
import io.github.ezio4518.questline.system.openIfPossible
import kotlinx.coroutines.launch

private const val CALENDAR = "calendar"
private const val IS_WAITING = "is_waiting"

/** Asks for the calendar. Only an activity can do that, and only while it is being created. */
internal class CalendarAccess(
    private val activity: ComponentActivity,
    private val feed: CalendarFeed,
    private val settings: SettingsRepository,
    private val answers: PermissionAnswers
) : CalendarActions {
    /** The user can come back from the phone's settings to an activity that was made again. */
    private val kept = activity.keep(CALENDAR)
    private var waitsForPermission: Boolean
        get() = kept.getBoolean(IS_WAITING)
        set(value) = kept.putBoolean(IS_WAITING, value)

    private val question = PermissionQuestion(activity, READ_CALENDAR) { answer ->
        when (answer) {
            PermissionAnswer.GIVEN -> {
                answers.decided(Permission.CALENDAR, isGranted = true)
                turnOn()
            }

            PermissionAnswer.REFUSED -> {
                answers.decided(Permission.CALENDAR, isGranted = false)
                change { it.copy(isOffered = false) }
            }

            PermissionAnswer.CLOSED -> answers.closed(Permission.CALENDAR)

            PermissionAnswer.NOT_SHOWN -> {
                waitsForPermission = true
                answers.asked(Permission.CALENDAR)
                activity.openIfPossible(activity.appSettingsIntent())
            }
        }
    }

    override fun connect() = if (activity.mayReadCalendar()) turnOn() else question.ask()

    override fun fix(problem: CalendarProblem) = when (problem) {
        CalendarProblem.NOT_ALLOWED -> connect()
        CalendarProblem.NO_CALENDAR -> activity.openIfPossible(accountsIntent())
    }

    override fun open(event: EventLink) = activity.openIfPossible(eventIntent(event))

    override fun answered(day: EventDay, asksNextTime: Boolean) =
        change { it.copy(asked = it.asked.with(day, asksNextTime)) }

    override fun askAgain(day: EventDay) = change { it.copy(asked = it.asked.without(day)) }

    /** To be called on every return to the app. */
    fun check() {
        val isAllowed = activity.mayReadCalendar()
        answers.found(Permission.CALENDAR, isAllowed)
        if (waitsForPermission && isAllowed) {
            waitsForPermission = false
            turnOn()
        }
        feed.check()
    }

    private fun turnOn() {
        change { it.answered(isOn = true) }
        feed.check()
    }

    private fun change(change: (CalendarSettings) -> CalendarSettings) {
        activity.lifecycleScope.launch {
            settings.update { it.copy(calendar = change(it.calendar)) }
        }
    }
}
