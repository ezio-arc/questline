package io.github.ezio4518.questline.core.words

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertFalse

class SettingsTextsTest {
    private val texts = GenZWords.settings

    @Test
    fun aPhoneSaysThatCrashReportsGoAlong() {
        assertContains(texts.shareUsageDetail(isPhone = true), "Crash reports go along")
    }

    @Test
    fun aMacSaysThatItSendsNone() {
        val detail = texts.shareUsageDetail(isPhone = false)
        assertContains(detail, "sends no crash reports")
        assertFalse("phone" in detail, detail)
    }
}
