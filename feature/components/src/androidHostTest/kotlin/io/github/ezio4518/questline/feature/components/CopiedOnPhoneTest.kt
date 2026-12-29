package io.github.ezio4518.questline.feature.components

import android.content.ClipDescription
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CopiedOnPhoneTest {
    private fun clip(vararg types: String) = ClipDescription("", arrayOf(*types))

    @Test
    fun aTextFromAWebPageCounts() {
        assertTrue(clip("text/plain").hasText())
        assertTrue(clip("text/html").hasText())
    }

    @Test
    fun aPictureIsNoText() {
        assertFalse(clip("image/png", "text/uri-list").hasText())
        assertFalse((null as ClipDescription?).hasText())
    }
}
