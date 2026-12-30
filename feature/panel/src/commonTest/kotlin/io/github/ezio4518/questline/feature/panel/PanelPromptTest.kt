package io.github.ezio4518.questline.feature.panel

import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.feature.prompts.Prompt
import io.github.ezio4518.questline.feature.prompts.PromptAnswer
import io.github.ezio4518.questline.feature.prompts.WayOut
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.datetime.LocalDate

class PanelPromptTest {
    private val task = TaskId("rent")
    private val today = LocalDate(2026, 12, 24)

    @Test
    fun enterOnlyAnswersAPlainQuestion() {
        val push = Prompt.ConfirmPush(task, "Pay rent")
        assertEquals(PromptAnswer.Push(task), push.answerOfEnter())
        assertNull(Prompt.PickDate(task, planned = today, today = today).answerOfEnter())
        val boss = Prompt.FinalBoss(task, "Pay rent", pushCount = 3, since = null, today)
        assertNull(boss.answerOfEnter())
        assertNull(Prompt.WhichOnes(task, "Pay rent", WayOut.DELETE).answerOfEnter())
    }
}
