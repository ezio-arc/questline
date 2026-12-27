package io.github.ezio4518.questline.logging

import android.content.Context
import com.posthog.PersonProfiles
import com.posthog.PostHogEvent
import com.posthog.android.PostHogAndroid
import com.posthog.android.PostHogAndroidConfig
import io.github.ezio4518.questline.POSTHOG_TOKEN
import io.github.ezio4518.questline.core.analytics.Analytics
import io.github.ezio4518.questline.core.analytics.AnalyticsEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** The project is in the EU, and its events can't be moved to another region. */
private const val HOST = "https://eu.i.posthog.com"

/** PostHog adds these by itself. No number of ours needs them. */
private val surplus = setOf(
    "\$network_carrier",
    "\$timezone",
    "\$user_agent",
    "\$raw_user_agent"
)

/** Sends the events to PostHog, under a random id that this installation gets from PostHog. */
class PostHogAnalytics(context: Context, private val scope: CoroutineScope) : Analytics {
    /** The start of PostHog is slow enough to hold up a screen. One at a time keeps the order. */
    private val oneByOne = Dispatchers.IO.limitedParallelism(1)

    /** Made for the first event, so PostHog hears nothing from a user who doesn't share the usage. */
    private val postHog by lazy { PostHogAndroid.with(context, config()) }

    override fun track(event: AnalyticsEvent) {
        scope.launch(oneByOne) { postHog.capture(event.name, properties = event.properties) }
    }
}

private fun config() = PostHogAndroidConfig(
    projectToken = POSTHOG_TOKEN,
    host = HOST,
    captureApplicationLifecycleEvents = false,
    captureDeepLinks = false,
    captureScreenViews = false,
    capturePushNotificationSubscriptions = false,
    capturePushNotificationOpened = false
).apply {
    personProfiles = PersonProfiles.NEVER
    setDefaultPersonProperties = false
    preloadFeatureFlags = false
    surveys = false
    disableGeoIp = true
    addBeforeSend { it.onlyOurs() }
}

/**
 * PostHog's own events start with a dollar sign. A setting on its website can turn some of them on,
 * such as crashes, and the message of a crash can repeat a task title.
 */
internal fun PostHogEvent.onlyOurs(): PostHogEvent? =
    if (event.startsWith("$")) null else apply { properties?.keys?.removeAll(surplus) }
