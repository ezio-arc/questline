package io.github.ezio4518.questline.logging

import io.github.ezio4518.questline.core.analytics.stopsFor
import io.github.ezio4518.questline.core.data.StopSource
import io.github.ezio4518.questline.core.data.Stoppable
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private val LONGEST_WAIT = 20.seconds

/**
 * Reads the stops from the feature flags of our PostHog project. PostHog keeps the last answer on
 * the phone, so a stop also holds offline.
 *
 * @param build the version code. The flag `stop-panel-7` stops the panel in version 7 alone.
 * @param scope lives as long as the app, so an answer counts even when nobody waits for it any more.
 */
class PostHogStops(
    private val client: PostHogClient,
    private val build: Int,
    private val scope: CoroutineScope
) : StopSource {
    private val current = MutableStateFlow<Set<Stoppable>?>(null)

    override val stopped: Flow<Set<Stoppable>> =
        current.onStart { if (current.value == null) read() }.filterNotNull()

    override suspend fun refresh(): Boolean {
        val hasAnswer = CompletableDeferred<Boolean>()
        client.use {
            reloadFeatureFlags { answer ->
                scope.launch {
                    read()
                    hasAnswer.complete(!answer.errorsLoading)
                }
            }
        }
        return withTimeoutOrNull(LONGEST_WAIT) { hasAnswer.await() } == true
    }

    private suspend fun read() {
        current.value = client.use { stopsFor(build) { isFeatureEnabled(it) } }
    }
}
