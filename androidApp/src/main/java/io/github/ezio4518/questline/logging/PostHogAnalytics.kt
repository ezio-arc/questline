package io.github.ezio4518.questline.logging

import io.github.ezio4518.questline.core.analytics.Analytics
import io.github.ezio4518.questline.core.analytics.AnalyticsEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

/** Sends the events to PostHog. */
class PostHogAnalytics(private val client: PostHogClient, private val scope: CoroutineScope) :
    Analytics {
    override fun track(event: AnalyticsEvent) {
        // Undispatched, so that the place in the queue is taken before the caller goes on.
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            client.use { capture(event.name, properties = event.properties) }
        }
    }

    override fun forgetWaiting() {
        scope.launch(start = CoroutineStart.UNDISPATCHED) { client.deleteWaiting() }
    }
}
