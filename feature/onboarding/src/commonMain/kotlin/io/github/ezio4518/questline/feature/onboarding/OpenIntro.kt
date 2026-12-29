package io.github.ezio4518.questline.feature.onboarding

import io.github.ezio4518.questline.core.data.SettingsRepository
import io.github.ezio4518.questline.core.model.Intro
import kotlinx.coroutines.flow.first

/**
 * Opens the pages on a device that hasn't shown them. The tasks can be here already, because Android
 * brings its backup to a new phone, but the login and what the phone allows are not in that.
 */
suspend fun SettingsRepository.openIntroOnNewDevice() {
    if (settings.first().intro == Intro.UNKNOWN) update { it.copy(intro = Intro.OPEN) }
}
