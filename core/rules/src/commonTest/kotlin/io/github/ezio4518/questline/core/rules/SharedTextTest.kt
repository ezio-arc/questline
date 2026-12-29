package io.github.ezio4518.questline.core.rules

import io.github.ezio4518.questline.core.model.Task
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private const val LINK = "https://www.example.com/pasta?x=1"

class SharedTextTest {
    private fun assertShared(title: String, notes: String?, shared: CopiedMessage?) =
        assertEquals(CopiedMessage(title, notes = notes), shared?.copy(isTitledByRules = false))

    @Test
    fun aPageOfABrowser() = assertShared("Best pasta", LINK, readShared("Best pasta", LINK))

    @Test
    fun aMessageOfAChat() =
        assertShared("Call the bank", null, readShared(subject = null, text = " Call the  bank "))

    @Test
    fun aMessageWithALinkKeepsBoth() =
        assertShared("Look at this", "Look at this $LINK", readShared(null, "Look at this $LINK"))

    @Test
    fun aLinkAloneIsCalledAfterItsSite() =
        assertShared("example.com", LINK, readShared(subject = "", text = LINK))

    @Test
    fun onlyTheFirstLineIsTheTitle() =
        assertShared("Milk", "Milk\nEggs", readShared(null, "Milk\nEggs\n"))

    @Test
    fun aSubjectWithoutAText() = assertShared("Best pasta", null, readShared("Best pasta", null))

    @Test
    fun aTitleThatIsTooLongIsWholeInTheNotes() {
        val long = "word ".repeat(40).trim()
        val shared = checkNotNull(readShared(long, LINK))
        assertEquals(long.take(Task.MAX_TITLE_LENGTH).trim(), shared.title)
        assertEquals("$long\n$LINK", shared.notes)
    }

    @Test
    fun anEmojiIsNeverCutInHalf() {
        val before = "x".repeat(Task.MAX_TITLE_LENGTH - 1)
        assertEquals(before, readShared("$before😀", null)?.title)
    }

    @Test
    fun notesStayBelowTheLimit() {
        val notes = readShared("Book", "y".repeat(Task.MAX_NOTES_LENGTH * 2))?.notes
        assertEquals(Task.MAX_NOTES_LENGTH, notes?.length)
    }

    @Test
    fun charactersThatTheServerRefusesAreLeftOut() =
        assertShared("Call mum", null, readShared(null, "Call\u0000 mum\u0007"))

    @Test
    fun aLinkInAListOrInBracketsIsCalledAfterItsSite() {
        for (text in listOf("- $LINK", "1. $LINK", "($LINK)", "• $LINK\n• $LINK")) {
            assertEquals("example.com", readShared(null, text)?.title, text)
        }
    }

    @Test
    fun everyLinkThatOpensStaysOutOfTheTitle() {
        for (link in listOf("Https://example.com/a", "www.example.com/a", "WWW.Example.com")) {
            assertEquals("Look at this", readShared(null, "Look at this $link")?.title, link)
            assertEquals("example.com", readShared(null, link)?.title, link)
        }
    }

    @Test
    fun nothingIsLeftOfWhatStoodAroundALink() {
        for (around in listOf("(%)", "[%].", "<%>", "*%*", "**(%)**", "%.")) {
            val text = "Look at this " + around.replace("%", LINK)
            assertEquals("Look at this", readShared(null, text)?.title, text)
        }
    }

    @Test
    fun theSameTextIsInTheNotesOnce() {
        val long = "word ".repeat(40).trim()
        assertEquals(long, readShared(long, long)?.notes)
    }

    @Test
    fun aHeadingOverTwoLinesIsOneTitle() =
        assertEquals("Trip Berlin", readShared("Trip\nBerlin", LINK)?.title)

    @Test
    fun aLinkCanBeInAnyCaseAndEndASentence() {
        assertEquals("example.com", readShared(null, "HTTPS://example.com/a")?.title?.lowercase())
        assertEquals("example.com", readShared(null, "https://example.com).")?.title)
    }

    @Test
    fun nothingToMakeATaskOf() {
        assertNull(readShared(null, null))
        assertNull(readShared(" ", "\n\u0000"))
        assertNull(readShared(null, "https:///"))
    }
}
