package io.github.ezio4518.questline.core.words

import io.github.ezio4518.questline.core.model.IntroStep
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertFalse

class OnboardingTextsTest {
    private val texts = GenZWords.onboarding

    private fun read(step: IntroStep, hasNotch: Boolean) =
        texts.title(step, hasNotch) + " " + texts.detail(step, isPhone = false, hasNotch)

    @Test
    fun aMacWithoutANotchHearsOfTheMenuBarAndTheShortcut() {
        val page = read(IntroStep.NOTCH, hasNotch = false)
        assertContains(page, "menu bar")
        assertContains(page, "⌃⌥Q")
        assertFalse("pointer" in page, page)
    }

    @Test
    fun nothingNamesANotchThatIsNotThere() {
        val all = IntroStep.ON_MAC.map { read(it, hasNotch = false) } +
            MacTexts.openPanel(hasNotch = false) +
            MacTexts.settings(hasNotch = false)
        for (text in all) assertFalse(text.contains("notch", ignoreCase = true), text)
    }

    @Test
    fun aMacWithANotchHearsOfIt() {
        assertContains(read(IntroStep.NOTCH, hasNotch = true), "notch")
        assertContains(MacTexts.openPanel(hasNotch = true), "notch")
    }
}
