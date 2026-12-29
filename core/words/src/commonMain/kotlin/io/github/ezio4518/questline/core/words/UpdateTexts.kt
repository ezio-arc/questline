package io.github.ezio4518.questline.core.words

import io.github.ezio4518.questline.core.model.UpdateStep

/** The texts around a new version of the app. They are plain in every wording mode. */
object UpdateTexts {
    const val TITLE = "Automatic updates"
    const val OFF = "Off"
    const val OFF_DETAIL = "Allow Questline to install new versions"
    const val NO_ROOM = "There isn't enough space for the new version."
    const val NO_SETTING = "This phone has no such setting, so the app can't update itself."

    fun step(step: UpdateStep): String = when (step) {
        UpdateStep.ALLOW ->
            "A new version is ready. Allow Questline to install it, and it stays up to date by itself."

        UpdateStep.CONFIRM ->
            "A new version is ready. Tap to install it. The app closes for a moment."

        UpdateStep.BY_HAND ->
            "A new version is ready, but Questline can't install it where it is. Tap to get it."
    }
}
