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
    fun theEndOfTheDayIsTodayOnlyWithoutAnotherDay() {
        assertRead("Send the deck", "tomorrow", "Please send the deck by EOD tomorrow")
        assertRead("Send the deck", "friday", "Please send the deck by EOD Friday")
        assertRead("Send the deck", "friday", "Please send the deck friday, by EOD")
        assertRead("Send the deck", "today", "Please send the deck by EOD")
        assertRead("Send the deck by EOD", "tomorrow", "Tomorrow please send the deck by EOD")
    }

    @Test
    fun theDayAfterTomorrowIsOneDay() {
        assertRead("Do it", "day after tomorrow", "Can you do it day after tomorrow")
        assertRead("Do it", "day after tomorrow 5pm", "Do it by the day after tomorrow, 5pm")
        assertRead("Tidy up the day after", "", "Tidy up the day after")
    }

    @Test
    fun onlyTheWordsOfTheDayAreCut() {
        assertRead("Look at this", "today", "Can you look at this today?")
        assertRead("Work on this", "today", "please work on this today")
        assertRead("What are you working on", "today", "What are you working on today?")
        assertRead("Look at this", "friday", "Can you look at this friday?")
        assertRead("Book the room", "friday", "book the room for friday")
        assertRead("Book the room", "friday", "book the room for this friday")
        assertRead("The rent is due", "friday", "The rent is due friday")
        assertRead("Send it to Ravi", "friday", "Send it (by friday) to Ravi")
        assertRead("Send it, then call", "friday", "Send it by friday, then call")
        assertRead("Send friday's numbers", "friday", "Send friday's numbers by friday")
        assertRead("Send the friday report", "friday", "Send the friday report by friday")
        assertRead("Bhej do", "friday 5pm", "friday ko 5 baje bhej do")
    }

    @Test
    fun theDeadlineComesFromTheSentenceThatAsks() {
        assertRead(
            "Update the invite",
            "today",
            "Meeting moved to monday. Can you update the invite today"
        )
        assertRead(
            "It is broken since friday",
            "friday",
            "It is broken since friday. Can you fix it by friday"
        )
        assertRead("Send the deck", "today", "Send the deck by EOD. The review is on friday")
        assertRead("Send it", "5pm", "Send it by 5pm. The demo is tomorrow")
        assertRead("Call me", "tomorrow 5pm", "Call me\ntomorrow\n5 pm")
    }

    @Test
    fun whatHappenedIsNoDeadline() {
        for (text in listOf(
            "The build broke at 10:32",
            "The server went down again at 10:32",
            "Meeting moved to monday",
            "Interview rescheduled to thursday 3pm",
            "The build failed at 10:32 on monday"
        )) {
            assertRead(text, "", text)
        }
        assertRead("The build broke at 10:32", "", "The build broke at 10:32. Can you look")
        assertRead("Fix the failed test", "tomorrow", "Fix the failed test tomorrow")
        assertRead("Fix what broke", "friday", "Fix what broke by friday")
    }

    @Test
    fun hinglishSaysWhichHalfOfTheDay() {
        assertRead("Call karna", "7am", "subah 7 baje call karna")
        assertRead("Call karna", "9pm", "raat 9 baje call karna")
        assertRead("Call karna", "today 9pm", "aaj raat ko 9 baje call karna")
        assertRead("Call karna", "12am", "raat 12 baje call karna")
        assertRead("Call karna", "8pm", "8 baje shaam call karna")
        assertRead("Call karna", "5:30pm", "5:30 baje call karna")
        assertRead("Call karna", "11am", "dopahar 11 baje call karna")
        assertRead("Bhej do", "tomorrow 7am", "kal tak subah 7 baje bhej do")
    }

    @Test
    fun aDeniedUrgentIsNoMainTask() {
        for (text in listOf(
            "It isn't urgent",
            "It isn’t that urgent",
            "Nothing urgent, just clean the desk",
            "No urgent work left",
            "Don't need it urgently",
            "Urgent nahi hai"
        )) {
            assertEquals(emptyList(), read(text).asks, text)
        }
        assertEquals(listOf("!"), read("No, urgent work comes first").asks)
        assertEquals(listOf("!"), read("It is not done. Urgent").asks)
    }

    @Test
    fun theStampOfAChatInTheBrowserIsNoDeadline() {
        for (stamp in listOf("10:32, 24/12/2026", "10:32 am, 24/12/2026", "24.12.26, 10:32:05")) {
            assertRead("Send the deck", "", "[$stamp] Ravi: please send the deck")
        }
    }

    @Test
    fun theHeaderOfTeamsIsNoTitle() {
        val header = "[15:12] Firstname Lastname"
        assertRead("Send the deck", "", "$header\nplease send the deck")
        assertRead("Send the deck", "", "$header: please send the deck")
        assertRead("Send the deck", "", "[15:12] please send the deck")
    }

    @Test
    fun aTimeBelowALineThatIsNoNameCounts() {
        assertRead(
            "Dentist appointment",
            "5:30pm",
            """
                Dentist appointment
                5:30 pm
                Bring the old reports
            """.trimIndent()
        )
        assertRead(
            "Send the deck",
            "",
            """
                Ravi
                10:32 AM
                send the deck
                10:35 AM
                and the notes
            """.trimIndent()
        )
    }

    @Test
    fun afterAStampAnySenderGoes() {
        for (sender in listOf("+91 98765 43210", "ravi from work", "Jean-Luc O'Brien")) {
            assertRead("Send the money", "", "[24/12, 10:32 am] $sender: send the money")
        }
        assertRead("Note to all: send it", "", "[24/12, 10:32 am] Ravi: Note to all: send it")
    }

    @Test
    fun aGreetingGoesWithTheNameBehindIt() {
        assertRead("Push a fix", "", "Hey Ravi can you push a fix")
        assertRead("Push a fix", "", "hi ravi please push a fix")
        assertRead("Push a fix", "", "hey can you push a fix")
        assertRead("Ravi needs a fix", "", "Hey Ravi needs a fix")
    }

    @Test
    fun aModelNamesOnlyTheDayAtTheEndTwice() {
        fun titled(message: String, answer: String) = read(message).titled(answer)?.title
        val report = "Hi, the report. Send it by friday"
        assertEquals("Send Friday report", titled(report, "Send Friday report by Friday"))
        val bill = "The gas bill came. It is due on friday"
        assertEquals("Pay the gas bill", titled(bill, "Pay the gas bill due on Friday"))
        val deck = "The deck is late. Send it by friday 5pm"
        assertEquals("Send the deck", titled(deck, "Send the deck by Friday 5pm"))
    }

    @Test
    fun shortWordsCanTellWhatAMessageIsAbout() {
        fun titled(message: String, answer: String) = read(message).titled(answer)?.title
        val bug = "The bug is back in the API. Can you look"
        assertEquals("Fix the bug in the API", titled(bug, "Fix the bug in the API"))
        val qa = "Nobody can test, QA is down. Bring it back"
        assertEquals("Get QA environment up", titled(qa, "Get QA environment up"))
        val login = "Can you help with that login page? It is slow"
        val answer = """
            Task:

            "Help with login page"
        """.trimIndent()
        assertEquals("Help with login page", titled(login, answer))
        assertNull(titled(login, "Sorry, I can't help with that"))
        assertNull(titled(login, "I’m not able to open the login page"))
        assertNull(titled(login, "Write it to them"))
        assertNull(titled(login, "Login"))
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
