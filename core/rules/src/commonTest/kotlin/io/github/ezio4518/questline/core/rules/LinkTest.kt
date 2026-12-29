package io.github.ezio4518.questline.core.rules

import kotlin.test.Test
import kotlin.test.assertEquals

class LinkTest {
    private fun shown(text: String) = linksIn(text).map { text.substring(it.range) }

    private fun addresses(text: String) = linksIn(text).map { it.address }

    @Test
    fun everyLinkOfATextIsFound() {
        assertEquals(
            listOf("https://a.example/x?y=1&z=2#top", "http://b.example"),
            shown("See https://a.example/x?y=1&z=2#top\nand http://b.example too")
        )
        assertEquals(emptyList(), shown("Nothing here, not even me@www.example.com"))
    }

    @Test
    fun theSentenceAroundItIsNoPartOfIt() {
        assertEquals(listOf("https://a.example/x"), shown("Read https://a.example/x."))
        assertEquals(listOf("https://a.example/x"), shown("(see https://a.example/x), then go"))
        assertEquals(listOf("https://a.example/x"), shown("<https://a.example/x|the page>"))
        assertEquals(listOf("https://a.example/x_(y)"), shown("https://a.example/x_(y)!"))
    }

    @Test
    fun aLinkWithoutHttpOpensToo() {
        assertEquals(listOf("https://www.example.com/a"), addresses("www.example.com/a"))
        assertEquals(emptyList(), addresses("www.example and example.com"))
    }

    @Test
    fun theCapitalOfAPhoneKeyboardIsNoProblem() {
        assertEquals(listOf("https://a.example/Page"), addresses("Https://a.example/Page"))
        assertEquals(listOf("https://Www.example.com"), addresses("Www.example.com"))
    }

    @Test
    fun onlyPagesOpen() {
        assertEquals(emptyList(), addresses("javascript:alert(1) file:///etc/hosts tel:123"))
        assertEquals(emptyList(), addresses("https:// and https://..."))
    }
}
