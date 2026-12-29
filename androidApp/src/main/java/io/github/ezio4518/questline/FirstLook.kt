package io.github.ezio4518.questline

import io.github.ezio4518.questline.core.data.Quests
import io.github.ezio4518.questline.core.data.SettingsRepository
import io.github.ezio4518.questline.core.model.AppSettings
import io.github.ezio4518.questline.core.model.Intro
import io.github.ezio4518.questline.feature.onboarding.openIntroForNewUser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * What a screen needs before it can draw anything.
 *
 * @param scope lives as long as the app, so an activity that Android makes again has it at once.
 */
class FirstLook(repository: SettingsRepository, quests: Quests, scope: CoroutineScope) {
    /** Null until they are read, and until the app knows whether this user is new. */
    val settings: StateFlow<AppSettings?> = repository.settings.map {
        if (it.intro == Intro.UNKNOWN) {
            repository.openIntroForNewUser(quests)
            repository.settings.first()
        } else {
            it
        }
    }.stateIn(scope, SharingStarted.Lazily, null)
}
