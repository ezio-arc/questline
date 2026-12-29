package io.github.ezio4518.questline.mac

import kotlin.test.Test
import kotlin.test.assertEquals

class OpenOnMacTest {
    @Test
    fun anAddressOfTheUserIsEncodedForOlderMacs() {
        val table = mapOf(
            "https://a.example/x?y=1&z=a%20b#top" to "https://a.example/x?y=1&z=a%20b#top",
            "https://a.example/[1]^" to "https://a.example/%5B1%5D%5E",
            "https://a.example/\u0939" to "https://a.example/%E0%A4%B9",
            "https://a.example/100%" to "https://a.example/100%25"
        )
        for ((address, encoded) in table) assertEquals(encoded, address.encoded())
    }
}
