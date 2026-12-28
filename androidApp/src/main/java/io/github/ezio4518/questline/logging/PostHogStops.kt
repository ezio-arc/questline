package io.github.ezio4518.questline.logging

import io.github.ezio4518.questline.core.data.StopSource
import io.github.ezio4518.questline.core.data.Stoppable
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private val LONGEST_WAIT = 20.seconds

/**
 * Reads the stops from the feature flags of our PostHog project. PostHog keeps the last answer on
 * the phone, so a stop also holds offline.
 *
 * @param build the version code. The flag `stop-panel-7` stops the panel in version 7 alone.
 */
class PostHogStops(private val client: PostHogClient, private val build: Int) : StopSource {
    private val current = MutableStateFlow<Set<Stoppable>?>(null)

    override val stopped: Flow<Set<Stoppable>> =
        current.onStart { if (current.value == null) read() }.filterNotNull()

    override suspend fun refresh(): Boolean {
        val hasAnswer = CompletableDeferred<Boolean>()
        withContext(client.oneByOne) {
            client.postHog.reloadFeatureFlags { hasAnswer.complete(!it.errorsLoading) }
        }
        val isDone = withTimeoutOrNull(LONGEST_WAIT) { hasAnswer.await() } == true
        read()
        return isDone
    }

    private suspend fun read() = withContext(client.oneByOne) {
        current.value = stopsFor(build) { client.postHog.isFeatureEnabled(it) }
    }
}

internal fun stopsFor(build: Int, isOn: (String) -> Boolean): Set<Stoppable> =
    Stoppable.entries.filter { isOn(it.key) || isOn("${it.key}-$build") }.toSet()
