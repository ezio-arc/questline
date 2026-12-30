package io.github.ezio4518.questline.feature.components

import androidx.compose.runtime.saveable.SaverScope
import io.github.ezio4518.questline.core.model.Area
import io.github.ezio4518.questline.core.model.Task
import io.github.ezio4518.questline.core.rules.CopiedMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

class QuickAddInputTest {
    private val today = LocalDate(2026, 12, 24)

    private fun QuickAddInput.title() = read(today).title

    /** `call mom fri`, after a tap on the highlighted `fri`. */
    private val friInTitle = QuickAddInput("call mom fri").let {
        it.without(it.read(today).tokens.single())
    }

    @Test
    fun aTappedWordStaysInTheTitle() {
        assertEquals("call mom", QuickAddInput("call mom fri").title())
        assertEquals("call mom fri", friInTitle.title())
        assertEquals(today, friInTitle.read(today).plannedDate)
    }

    @Test
    fun itMovesWithTheTextAroundIt() {
        assertEquals("please call mom fri", friInTitle.edited("please call mom fri").title())
        assertEquals("call mom fri", friInTitle.edited("call mom fri 9am").title())
        assertEquals("mom fri", friInTitle.edited("mom fri").title())
    }

    @Test
    fun itCountsAgainOnceItChanges() {
        assertEquals("call mom", friInTitle.edited("call mom sat").title())
        val deleted = friInTitle.edited("call mom ")
        assertEquals("call mom", deleted.edited("call mom sat").title())
    }

    @Test
    fun itSurvivesTurningThePhone() {
        val saved = with(QuickAddInput.Saver) { SaverScope { true }.save(friInTitle) }
        assertEquals(friInTitle, QuickAddInput.Saver.restore(saved!!))
    }

    @Test
    fun aPlainTextKeepsAllOfItsWords() {
        val text = "Wow! Sale tomorrow 9am or 10am, every mon fri?"
        val plain = QuickAddInput.plain(text, today)
        assertEquals(text, plain.title())
        assertEquals(text, plain.edited("$text sun").title())
        assertEquals(LocalDate(2026, 12, 27), plain.edited("$text sun").read(today).plannedDate)
    }

    @Test
    fun aMessageStandsAsAQuickAddLine() {
        val message =
            CopiedMessage("Fix 9am report", listOf("tomorrow", "5pm", "#work"), "All of it")
        val input = QuickAddInput.of(message, today)
        val read = input.read(today)
        assertEquals("Fix 9am report tomorrow 5pm #work", input.text)
        assertEquals("Fix 9am report", read.title)
        assertEquals(LocalTime(17, 0), read.reminderTime)
        assertEquals("All of it", input.edited("Fix it tomorrow").read(today).notes)

        val saved = with(QuickAddInput.Saver) { SaverScope { true }.save(input) }
        assertEquals(input, QuickAddInput.Saver.restore(saved!!))
    }

    @Test
    fun aTapSetsTheAreaAndAWordInTheTextCountsMore() {
        val work = QuickAddInput("call mum fri").inArea(Area.WORK, today)
        assertEquals(Area.WORK, work.read(today).area)
        assertEquals("call mum fri", work.text)
        assertEquals(Area.PERSONAL, work.edited("call mum #personal").read(today).area)
        assertEquals(Area.WORK, work.edited("call dad").read(today).area)

        val saved = with(QuickAddInput.Saver) { SaverScope { true }.save(work) }
        assertEquals(work, QuickAddInput.Saver.restore(saved!!))
    }

    @Test
    fun aTapTakesTheWordOutOfTheText() {
        val typed = QuickAddInput("call #work mum #personal fri")
        val changed = typed.inArea(Area.PERSONAL, today)
        assertEquals(Area.PERSONAL, changed.read(today).area)
        assertEquals("call mum", changed.title())

        assertNull(typed.inArea(null, today).read(today).area)
        val kept = friInTitle.edited("call mom fri #work").inArea(null, today)
        assertEquals("call mom fri", kept.title())
    }

    @Test
    fun aCopiedMessageThatChangesItsAreaStillWaitsForItsTitle() {
        val asks = listOf("tomorrow", "#work")
        val message = CopiedMessage("Hi", asks, "Hi, fix it", isTitledByRules = true)
        val changed = QuickAddInput.of(message, today).inArea(Area.PERSONAL, today)
        assertEquals("Hi tomorrow", changed.text)
        assertEquals(listOf("tomorrow"), changed.untitled?.asks)
        assertEquals("Hi, fix it", changed.notes)
    }

    @Test
    fun aTitleThatTheUserChangedWaitsForNoBetterOne() {
        val message = CopiedMessage("Hi", listOf("tomorrow"), "Hi, fix it", isTitledByRules = true)
        val input = QuickAddInput.of(message, today)
        assertEquals(message, input.untitled)
        assertNull(input.edited("Hi all tomorrow").untitled)
        assertNull(input.without(input.read(today).tokens.single()).untitled)
        assertNull(QuickAddInput.of(message.copy(isTitledByRules = false), today).untitled)
    }

    @Test
    fun typedNotesComeAlongAndNoWordOfThemCounts() {
        val input = QuickAddInput("call mom", notes = "  ask about fri 9am!\n")
        val read = input.read(today)
        assertEquals("ask about fri 9am!", read.notes)
        assertEquals(today, read.plannedDate)
        assertNull(read.reminderTime)
        assertNull(input.copy(notes = " \n").read(today).notes)

        val saved = with(QuickAddInput.Saver) { SaverScope { true }.save(input) }
        assertEquals(input, QuickAddInput.Saver.restore(saved!!))
    }

    @Test
    fun notesThatTheUserTypedAreNotBlankWithoutATitle() {
        assertTrue(QuickAddInput(" ", notes = "").isBlank)
        assertFalse(QuickAddInput(notes = "two photos").isBlank)
    }

    @Test
    fun aMessageBelongsToTheUserOnceTheyChangeIt() {
        val filled = QuickAddInput.of(CopiedMessage("Hi", listOf("fri"), "Hi, all of it"), today)
        assertTrue(filled.isFilled)
        assertFalse(filled.edited("Hi all fri").isFilled)
        assertFalse(filled.withNotes("Hi, half of it").isFilled)
        assertFalse(filled.inArea(Area.WORK, today).isFilled)
        assertFalse(filled.without(filled.read(today).tokens).isFilled)
        assertFalse(QuickAddInput("Hi", notes = "typed").isFilled)
    }

    @Test
    fun aGuessThatIsTappedAwayLeavesNothingBehind() {
        val message = CopiedMessage("Fix the export", listOf("day after tomorrow", "5pm", "!"))
        val input = QuickAddInput.of(message, today)
        val tokens = input.read(today).tokens
        for (token in tokens) {
            val rest = input.without(token)
            assertEquals("Fix the export", rest.title())
            assertEquals(tokens.size - 1, rest.read(today).tokens.size)
        }
        assertEquals("Fix the export", input.without(tokens).text)
        // Typed by the user, the same word stays.
        val typed = input.edited("${input.text} #work")
        assertEquals("Fix the export #work", typed.without(typed.read(today).tokens).title())
    }

    @Test
    fun aTitleThatEndsWithASmallWordKeepsIt() {
        val input = QuickAddInput.of(CopiedMessage("What to work on", listOf("today")), today)
        assertEquals("What to work on", input.title())
        assertEquals("What to work on", input.without(input.read(today).tokens).title())
    }

    @Test
    fun aMessageMakesWayForTheNextOneUntilItIsChanged() {
        val old = QuickAddInput.of(CopiedMessage("Old", notes = "Old, all of it"), today)
        val new = QuickAddInput.of(CopiedMessage("New"), today)
        val own = old.edited("Old one")
        assertEquals(new, draftFor(new, old))
        assertEquals(own, draftFor(new, own))
        assertEquals(old, draftFor(filled = null, old))
        assertEquals(QuickAddInput(), draftFor(filled = null, draft = null))
    }

    @Test
    fun withoutATextToReadTheFormSaysSo() {
        val nothing = QuickAddInput.ofCopied(message = null, today)
        assertTrue(nothing.foundNothing)
        assertEquals(nothing, draftFor(nothing, QuickAddInput.of(CopiedMessage("Old"), today)))
        assertFalse(nothing.edited("Hi").foundNothing)
    }

    @Test
    fun aMessageStillWaitsForItsTitleAfterATurnOfThePhone() {
        val message = CopiedMessage("Hi", listOf("tomorrow", "!"), "Hi, fix it", true)
        val input = QuickAddInput.of(message, today)
        val saved = with(QuickAddInput.Saver) { SaverScope { true }.save(input) }
        assertEquals(input, QuickAddInput.Saver.restore(saved!!))
    }

    @Test
    fun aLateTitleLeavesTheRestAsItIs() {
        val message = CopiedMessage("Hi", listOf("fri"), "Hi, fix it", isTitledByRules = true)
        val better = message.copy(title = "Fix it", isTitledByRules = false)
        val filled = QuickAddInput.of(message, today)
        val typed = filled.withNotes("Hi, fix it by noon").copy(area = Area.WORK)

        val titled = typed.titledBy(better, today)
        assertEquals("Fix it fri", titled.text)
        assertEquals("Hi, fix it by noon", titled.notes)
        assertEquals(Area.WORK, titled.area)
        assertFalse(titled.isFilled)
        assertNull(titled.untitled)
        assertTrue(filled.titledBy(better, today).isFilled)
    }

    @Test
    fun onlyNotesThatFitCanBeAdded() {
        val longest = "a".repeat(Task.MAX_NOTES_LENGTH)
        assertTrue(QuickAddInput("Hi", notes = longest).read(today).canBeAdded)
        assertTrue(QuickAddInput("Hi", notes = longest + "\n").read(today).canBeAdded)
        assertFalse(QuickAddInput("Hi", notes = longest + "a").read(today).canBeAdded)
        assertFalse(areNotesTooLong(longest + "\n"))
        assertTrue(areNotesTooLong(longest + "a"))
    }

    @Test
    fun onlyATitleThatFitsCanBeAdded() {
        assertFalse(QuickAddInput("tmrw 9am !").read(today).canBeAdded)
        assertTrue(QuickAddInput("a".repeat(140) + " tmrw").read(today).canBeAdded)
        assertFalse(QuickAddInput("a".repeat(141)).read(today).canBeAdded)
    }

    @Test
    fun aPastedTextFitsOnOneLine() {
        val pasted = listOf("Call ", " the bank", "", "today").joinToString("\r\n")
        assertEquals("Call the bank today", pasted.onOneLine())
        assertEquals("Call  the bank", "Call  the bank".onOneLine())
    }

    @Test
    fun aTapKeepsTheWordsAroundTheAreaApart() {
        fun textAfterATap(typed: String) = QuickAddInput(typed).inArea(Area.PERSONAL, today).text

        assertEquals("call mum ", textAfterATap("call mum #work "))
        assertEquals("call mum", textAfterATap("call mum #work"))
        assertEquals("call mum", textAfterATap("call #work mum"))
        assertEquals("call mum", textAfterATap("#work call mum"))
    }

    @Test
    fun aMessageKeepsTheAreaThatTheUserTappedBefore() {
        val message = QuickAddInput.of(CopiedMessage("Fix it", listOf("5pm", "#work"), ""), today)
        assertEquals(Area.WORK, message.orInArea(null, today).read(today).area)
        val mine = message.orInArea(Area.PERSONAL, today)
        assertEquals(Area.PERSONAL, mine.read(today).area)
        assertEquals("Fix it 5pm", mine.text)
    }
}
