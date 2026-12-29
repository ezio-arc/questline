package io.github.ezio4518.questline

import org.junit.Assert.assertEquals
import org.junit.Test

class PermissionAnswerTest {
    @Test
    fun aYesIsAYes() {
        assertEquals(PermissionAnswer.GIVEN, answer(isGiven = true, wasAsked = true))
    }

    @Test
    fun theFirstAndTheSecondNoAreBothRefusals() {
        assertEquals(PermissionAnswer.REFUSED, answer(canAsk = true))
        assertEquals(PermissionAnswer.REFUSED, answer(couldAsk = true, wasAsked = true))
    }

    @Test
    fun goingBackFromTheFirstQuestionIsNoAnswer() {
        assertEquals(PermissionAnswer.CLOSED, answer())
    }

    @Test
    fun afterTwoRefusalsThereIsNoQuestion() {
        assertEquals(PermissionAnswer.NOT_SHOWN, answer(wasAsked = true))
    }

    private fun answer(
        isGiven: Boolean = false,
        couldAsk: Boolean = false,
        canAsk: Boolean = false,
        wasAsked: Boolean = false
    ) = permissionAnswer(isGiven, couldAsk, canAsk, wasAsked)
}
