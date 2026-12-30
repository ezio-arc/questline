package io.github.ezio4518.questline.panel

import io.github.ezio4518.questline.core.model.PanelProblem
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/** Until then, the phone may still be on its way to tell the app that it was restarted. */
private val PHONE_IS_UP = 5.minutes

/**
 * A time in which nothing but a problem ends the panel. A restart of the phone and an update of the
 * app end it too, and nobody is to blame.
 *
 * @property boots how often the phone was started.
 * @property installed when the app was updated.
 */
internal data class Period(val boots: Int, val installed: Long) {
    override fun toString() = "$boots/$installed"

    companion object {
        fun of(text: String): Period? = text.split('/')
            .mapNotNull { it.toLongOrNull() }
            .takeIf { it.size == 2 }
            ?.let { (boots, installed) -> Period(boots.toInt(), installed) }
    }
}

/** Who ended the app the last time. */
internal enum class Ending { CRASH, USER, PHONE }

/**
 * What stays on disk about the panel.
 *
 * @property runsIn is there while the panel runs, and still there when the app ended without telling.
 * @property runsSince when that began, in milliseconds since 1970.
 * @property isEndedByUser on the page of the phone that lists the active apps.
 * @property isPaused we turned the panel off for everybody.
 * @property isRefused Android didn't let the panel start, and that is counted already.
 */
internal data class PanelMarks(
    val runsIn: Period? = null,
    val runsSince: Long = 0,
    val isEndedByUser: Boolean = false,
    val isPaused: Boolean = false,
    val isRefused: Boolean = false
)

/** Port for the disk. */
internal interface PanelMemory {
    fun read(): PanelMarks

    /** @param isUrgent waits for the disk, so not on the main thread. */
    fun write(marks: PanelMarks, isUrgent: Boolean = false)
}

/** Port for what only the phone knows. */
internal interface PhonePast {
    val period: Period
    val upFor: Duration

    /** In milliseconds since 1970. */
    val time: Long

    /** Null when the app didn't end after that [time], and where the phone doesn't say. */
    fun endingSince(time: Long): Ending?
}

/** @property isNew false until the panel has run again. */
internal data class Refusal(val wasPaused: Boolean, val isNew: Boolean)

/** Remembers how the panel ended, to know at the next start whether that was a problem. */
internal class PanelLife(private val memory: PanelMemory, private val phone: PhonePast) {
    /**
     * The panel runs.
     *
     * @param isOpenedByUser the app is on the screen, so the panel didn't come back by itself.
     * @return what ended the last run, or null when that was in order or nobody knows.
     */
    fun begin(isOpenedByUser: Boolean): PanelProblem? {
        val marks = memory.read()
        val problem = problemSince(marks, isOpenedByUser)
        // The app can end before a later write is done.
        memory.write(PanelMarks(phone.period, runsSince = phone.time), isUrgent = true)
        return problem
    }

    /** The end is in order. */
    fun end() = memory.write(PanelMarks())

    /** We turned the panel off for everybody. */
    fun pause() = memory.write(memory.read().copy(runsIn = null, isPaused = true))

    /** Somebody who ended the panel by hand gets it back with the app, and not before. */
    fun waitsForUser(): Boolean {
        val marks = memory.read()
        if (marks.isEndedByUser) return true
        val isEnded = marks.runsIn == phone.period &&
            phone.endingSince(marks.runsSince) == Ending.USER
        if (isEnded) memory.write(marks.copy(isEndedByUser = true))
        return isEnded
    }

    /** Android didn't let the panel start. */
    fun refuse(): Refusal {
        val marks = memory.read()
        memory.write(marks.copy(isRefused = true))
        return Refusal(wasPaused = marks.isPaused, isNew = !marks.isRefused)
    }

    private fun problemSince(marks: PanelMarks, isOpenedByUser: Boolean): PanelProblem? {
        val before = marks.runsIn ?: return null
        val now = phone.period
        return when {
            marks.isEndedByUser -> PanelProblem.ENDED_BY_USER
            before == now -> phone.endingSince(marks.runsSince)?.problem

            // After a restart the panel comes back by itself, unless the phone holds the app back.
            before.installed == now.installed && isOpenedByUser && phone.upFor > PHONE_IS_UP ->
                PanelProblem.STOPPED

            else -> null
        }
    }
}

private val Ending.problem: PanelProblem
    get() = when (this) {
        Ending.CRASH -> PanelProblem.CRASHED
        Ending.USER -> PanelProblem.ENDED_BY_USER
        Ending.PHONE -> PanelProblem.STOPPED
    }
