package io.github.ezio4518.questline.feature.panel

import io.github.ezio4518.questline.feature.prompts.Prompt
import io.github.ezio4518.questline.feature.prompts.PromptAnswer

/** Closes what lies on the panel first. Final Boss wants an answer, but must not hold the other app. */
fun PanelState.goBack(prompt: Prompt?, onAnswer: (PromptAnswer) -> Unit) = when {
    prompt is Prompt.FinalBoss -> close()
    prompt != null -> onAnswer(PromptAnswer.Close)
    draft != null -> leaveForm(::close)
    else -> close()
}
