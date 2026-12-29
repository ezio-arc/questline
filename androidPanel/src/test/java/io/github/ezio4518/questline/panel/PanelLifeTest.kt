package io.github.ezio4518.questline.panel

import io.github.ezio4518.questline.core.model.PanelProblem
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PanelLifeTest {
    private val memory = FakeMemory()
    private val phone = FakePast()
    private val life = PanelLife(memory, phone)

    /** The app ends without a word, and starts again an hour later. */
    private fun problemAfter(ending: Ending?, isOpenedByUser: Boolean = true): PanelProblem? {
        life.begin(isOpenedByUser = true)
        phone.end(ending)
        return life.begin(isOpenedByUser)
    }

    @Test
    fun theFirstStartAndAnEndInOrderAreNoProblem() {
        assertNull(life.begin(isOpenedByUser = true))
        phone.end(Ending.PHONE)
        life.end()
        assertNull(life.begin(isOpenedByUser = true))
    }

    @Test
    fun whoEndedThePanelIsToBlame() {
        assertEquals(PanelProblem.STOPPED, problemAfter(Ending.PHONE))
        assertEquals(PanelProblem.CRASHED, problemAfter(Ending.CRASH))
        assertEquals(PanelProblem.ENDED_BY_USER, problemAfter(Ending.USER))
    }

    @Test
    fun nobodyIsBlamedWhereThePhoneDoesNotSay() = assertNull(problemAfter(ending = null))

    @Test
    fun anEndFromBeforeTheLastStartCountsNoMore() {
        phone.end(Ending.USER)
        life.begin(isOpenedByUser = true)
        assertFalse(life.waitsForUser())
        assertNull(life.begin(isOpenedByUser = true))
    }

    @Test
    fun anUpdateIsNoProblem() {
        life.begin(isOpenedByUser = true)
        phone.period = phone.period.copy(installed = 9)
        phone.end(Ending.USER)
        assertNull(life.begin(isOpenedByUser = true))
    }

    @Test
    fun aPanelThatIsStillAwayAfterARestartWasHeldBack() {
        life.begin(isOpenedByUser = true)
        phone.period = phone.period.copy(boots = 4)
        assertEquals(PanelProblem.STOPPED, life.begin(isOpenedByUser = true))
    }

    @Test
    fun aPanelThatCameBackAfterARestartIsNoProblem() {
        life.begin(isOpenedByUser = true)
        phone.period = phone.period.copy(boots = 4)
        assertNull(life.begin(isOpenedByUser = false))
    }

    @Test
    fun justAfterARestartThePhoneGetsSomeTime() {
        life.begin(isOpenedByUser = true)
        phone.period = phone.period.copy(boots = 4)
        phone.upFor = 1.minutes
        assertNull(life.begin(isOpenedByUser = true))
    }

    @Test
    fun aUserWhoEndedItIsLeftAloneUntilTheAppOpens() {
        life.begin(isOpenedByUser = true)
        phone.end(Ending.USER)
        assertTrue(life.waitsForUser())
        phone.end(Ending.PHONE)
        phone.period = phone.period.copy(boots = 4)
        assertTrue(life.waitsForUser())
        assertEquals(PanelProblem.ENDED_BY_USER, life.begin(isOpenedByUser = true))
        assertFalse(life.waitsForUser())
    }

    @Test
    fun ourOwnStopIsNotBlamedOnThePhone() {
        life.begin(isOpenedByUser = true)
        phone.end(Ending.CRASH)
        life.pause()
        phone.end(Ending.PHONE)
        assertNull(life.begin(isOpenedByUser = true))
    }

    @Test
    fun aRefusalIsNewUntilThePanelRunsAgain() {
        assertEquals(Refusal(wasPaused = false, isNew = true), life.refuse())
        assertEquals(Refusal(wasPaused = false, isNew = false), life.refuse())
        life.begin(isOpenedByUser = true)
        life.pause()
        assertEquals(Refusal(wasPaused = true, isNew = true), life.refuse())
    }

    @Test
    fun aPeriodSurvivesTheDisk() {
        assertEquals(phone.period, Period.of(phone.period.toString()))
        assertNull(Period.of("3"))
        assertNull(Period.of("a/b"))
    }
}

internal class FakeMemory : PanelMemory {
    private var marks = PanelMarks()

    override fun read() = marks

    override fun write(marks: PanelMarks, isUrgent: Boolean) {
        this.marks = marks
    }
}

internal class FakePast : PhonePast {
    override var period = Period(boots = 3, installed = 7)
    override var upFor = 1.hours
    override var time = 1_000L
    private var ending: Ending? = null
    private var endedAt = 0L

    fun end(ending: Ending?) {
        time += 1_000
        this.ending = ending
        endedAt = time
        time += 1_000
    }

    override fun endingSince(time: Long) = ending.takeIf { endedAt >= time }
}
