package io.github.ezio4518.questline.logging

import io.github.ezio4518.questline.core.analytics.Analytics
import io.github.ezio4518.questline.core.analytics.AnalyticsEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Sends the events to PostHog. */
class PostHogAnalytics(private val client: PostHogClient, private val scope: CoroutineScope) :
    Analytics {
    override fun track(event: AnalyticsEvent) {
        scope.launch(client.oneByOne) {
            client.postHog.capture(event.name, properties = event.properties)
        }
    }
}
