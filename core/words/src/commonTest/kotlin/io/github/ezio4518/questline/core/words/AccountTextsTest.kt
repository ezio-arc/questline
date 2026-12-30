package io.github.ezio4518.questline.core.words

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertFalse

class AccountTextsTest {
    @Test
    fun theWarningCountsTheTasksThatWouldBeLost() {
        assertContains(AccountTexts.tasksAtRisk(1), " 1 task, or your last change to it, is only ")
        assertContains(AccountTexts.tasksAtRisk(3), " 3 tasks, or your last changes to them, are ")
        assertFalse("0" in AccountTexts.tasksAtRisk(0))
    }
}
