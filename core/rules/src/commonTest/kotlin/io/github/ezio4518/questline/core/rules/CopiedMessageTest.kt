package io.github.ezio4518.questline.core.rules

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CopiedMessageTest {
    private fun read(text: String) = assertNotNull(readMessage(text))

    private fun assertRead(title: String, asks: String, text: String) {
        val message = read(text)
        assertEquals(title to asks, message.title to message.asks.joinToString(" "), text)
    }

    @Test
    fun aRequestBecomesATask() {
        assertRead(
            "Push a fix before the demo",
            "tomorrow 5pm",
            "Ravi: hey, can you push a fix before the demo tomorrow 5 pm? also add a test"
        )
        assertRead(
            "Fill in the travel form",
            "friday",
            "Hi team, please fill in the travel form by Friday. Finance needs the copies."
        )
        assertRead(
            "Get numbers for Q3 split by country",
            "",
            "@sam can we get numbers for Q3 split by country?"
        )
    }

    @Test
    fun theWholeMessageIsInTheNotes() {
        val text = "Asha: please book the room. Ten people."
        assertEquals("Book the room", read(text).title)
        assertEquals(text, read(text).notes)
        assertNull(read("book the room").notes)
    }

    @Test
    fun hinglishDeadlines() {
        assertRead("Wo PR review kar dena", "tomorrow", "bhai kal tak wo PR review kar dena")
        assertRead("Call karna", "today 5pm", "aaj 5 baje call karna")
        assertRead("Call karna", "11am", "11 baje call karna")
        assertRead("Kal server down tha", "", "kal server down tha")
    }

    @Test
    fun aDayThatIsOverIsNoDeadline() {
        for (text in listOf("Broken since monday", "It failed last friday", "Red every monday")) {
            assertRead(text, "", text)
        }
    }

    @Test
    fun aShortNameNeedsAWordBefore() {
        assertRead("The cat sat in the sun", "", "The cat sat in the sun")
        assertRead("Send it", "saturday", "send it by sat")
    }

    @Test
    fun aListIsReadWithoutItsMarks() {
        assertRead("Send the deck", "", "- send the deck\n- book the room")
        assertRead("Send the deck", "", "1. send the deck\n2. book the room")
        assertRead("Send the deck", "", "---\nsend the deck")
        assertRead("3 copies of the form", "", "3 copies of the form")
    }

    @Test
    fun urgentIsAMainTask() {
        assertRead("Server is down, urgent", "!", "Server is down, urgent!!")
        assertRead("Not urgent, clean the desk", "", "Not urgent, clean the desk")
    }

    @Test
    fun aLinkOrAnAppOfWorkGivesTheArea() {
        assertRead("Review this", "#work", "Review this https://github.com/acme/app/pull/45")
        assertRead("Look", "#work", "look https://acme.slack.com/archives/C1/p2")
        assertRead("Look", "", "look https://notgithub.com/x")
        assertRead("Check the flow", "#work", "Https://www.github.com/acme/app check the flow")
        assertEquals(listOf("#work"), readMessage("Call Ravi", isFromWork = true)?.asks)
    }

    @Test
    fun theTimeOfTheMessageIsNoDeadline() {
        assertRead("Send the deck", "", "Ravi Kumar  [10:32 AM]\nplease send the deck")
        assertRead("Send the deck", "6pm", "Ravi Kumar\n  10:32 AM\nplease send the deck by 6pm")
        assertRead("Buy milk", "", "[24/12, 10:32 am] Mum: buy milk")
    }

    @Test
    fun aModelGivesABetterTitle() {
        val message = readMessage("Hi team, the export times out since monday. Fix it by friday")!!
        assertTrue(message.isTitledByRules)
        val titled = message.titled("“Fix the export timeout by Friday.”\nIt is late.")!!
        assertEquals("Fix the export timeout", titled.title)
        assertEquals(message.asks, titled.asks)
        assertEquals(message.notes, titled.notes)
        assertFalse(titled.isTitledByRules)
        // Only a day that the message asks for is in a chip, so another one stays readable.
        assertEquals("Export broken on tuesday", message.titled("Export broken on tuesday")?.title)
    }

    @Test
    fun anAnswerThatIsNoTitleIsLeftOut() {
        val message = readMessage("Hi team, the export times out. Fix it by friday")!!
        for (answer in listOf("", " \n ", "Friday", "Sorry, I can't help with that", "the")) {
            assertNull(message.titled(answer), answer)
        }
    }

    @Test
    fun aMessageThatIsItsOwnTitleNeedsNoModel() {
        assertFalse(readMessage("Buy milk")!!.isTitledByRules)
        assertFalse(readMessage("Look at this https://example.com/a")!!.isTitledByRules)
        assertFalse(readMessage("https://example.com/a")!!.isTitledByRules)
        assertFalse(readShared("Best pasta", "https://example.com/pasta")!!.isTitledByRules)
    }

    @Test
    fun nothingToMakeATaskOf() {
        assertNull(readMessage(" \n "))
        assertNull(readMessage("?!"))
    }
}
