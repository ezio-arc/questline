package io.github.ezio4518.questline.logging

import android.content.Context
import com.posthog.PersonProfiles
import com.posthog.PostHogEvent
import com.posthog.PostHogInterface
import com.posthog.android.PostHogAndroid
import com.posthog.android.PostHogAndroidConfig
import io.github.ezio4518.questline.POSTHOG_TOKEN
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/** The project is in the EU, and its events can't be moved to another region. */
private const val HOST = "https://eu.i.posthog.com"

/** PostHog adds these by itself. No number of ours needs them. */
private val surplus = setOf(
    "\$network_carrier",
    "\$timezone",
    "\$user_agent",
    "\$raw_user_agent"
)

/** The one connection to PostHog, under a random id that this installation gets from PostHog. */
class PostHogClient(context: Context) {
    /** The start of PostHog is slow enough to hold up a screen. One at a time keeps the order. */
    val oneByOne: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(1)

    /**
     * Only for [oneByOne]. Made when it is first needed, so PostHog hears nothing from a user who
     * doesn't share the usage.
     */
    val postHog: PostHogInterface by lazy { PostHogAndroid.with(context, config()) }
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
    sendFeatureFlagEvent = false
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
