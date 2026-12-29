package io.github.ezio4518.questline.logging

import io.github.ezio4518.questline.core.data.StopSource
import io.github.ezio4518.questline.core.data.Stoppable
import kotlinx.coroutines.flow.MutableStateFlow

/** For a build that no user gets, which doesn't talk to PostHog. Only an app test stops something here. */
class LocalStops : StopSource {
    override val stopped = MutableStateFlow(emptySet<Stoppable>())

    override suspend fun refresh(): Boolean = true
}
