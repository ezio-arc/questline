package io.github.ezio4518.questline.logging

import android.content.Context
import com.posthog.PersonProfiles
import com.posthog.PostHogEvent
import com.posthog.PostHogInterface
import com.posthog.PostHogInternal
import com.posthog.android.PostHogAndroid
import com.posthog.android.PostHogAndroidConfig
import curtains.Curtains
import io.github.ezio4518.questline.core.analytics.OwnNames
import io.github.ezio4518.questline.core.analytics.PostHogProject
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * What PostHog may add to an event of ours. `docs/observability.md` tells the users the same, and
 * the last two keep PostHog from making a profile or looking up a place.
 */
private val fromPostHog = setOf(
    "\$app_version",
    "\$app_build",
    "\$app_language",
    "\$locale",
    "\$os_name",
    "\$os_version",
    "\$device_manufacturer",
    "\$device_model",
    "\$screen_width",
    "\$screen_height",
    "\$screen_density",
    "\$is_emulator",
    "\$lib",
    "\$lib_version",
    "\$process_person_profile",
    "\$geoip_disable"
)

/** The name that PostHog gives it, so that events of an older version are found too. */
private const val WAITING = "posthog-disk-queue"

/**
 * The one connection to PostHog.
 *
 * @param waiting the folder with the events that PostHog didn't send yet, each in a file.
 * @param start runs when the connection is first needed, so PostHog hears nothing from a user who
 * doesn't share the usage.
 */
class PostHogClient(
    private val waiting: () -> File,
    private val start: suspend () -> PostHogInterface
) {
    private val oneAtATime = Mutex()
    private var postHog: PostHogInterface? = null

    /**
     * Never on the thread of the caller, because PostHog is slow enough to hold up a screen. The
     * calls are carried out in the order in which they came.
     */
    suspend fun <T> use(work: PostHogInterface.() -> T): T = oneAtATime.withLock {
        withContext(Dispatchers.IO) {
            val connected = postHog ?: start().also { postHog = it }
            connected.work()
        }
    }

    /**
     * PostHog has no function for this. It goes on without a file that is gone, but not without its
     * folder.
     */
    suspend fun deleteWaiting() = oneAtATime.withLock {
        withContext(Dispatchers.IO) {
            waiting().walk().filter { it.isFile }.forEach { it.delete() }
        }
    }
}

/** Under a random id that this installation gets from PostHog. */
fun postHogClient(context: Context): PostHogClient {
    val waiting = { File(context.cacheDir, WAITING) }
    return PostHogClient(waiting) {
        // PostHog listens to the list of open windows as it starts. Curtains makes that list on the
        // first look at it, which is safe only on the main thread.
        withContext(Dispatchers.Main) { Curtains.rootViews }
        PostHogAndroid.with(context, postHogConfig(waiting()))
    }
}

@OptIn(PostHogInternal::class)
internal fun postHogConfig(waiting: File) = PostHogAndroidConfig(
    projectToken = PostHogProject.TOKEN,
    host = PostHogProject.HOST,
    captureApplicationLifecycleEvents = false,
    captureDeepLinks = false,
    captureScreenViews = false,
    capturePushNotificationSubscriptions = false,
    capturePushNotificationOpened = false
).apply {
    storagePrefix = waiting.path
    personProfiles = PersonProfiles.NEVER
    setDefaultPersonProperties = false
    preloadFeatureFlags = false
    sendFeatureFlagEvent = false
    surveys = false
    disableGeoIp = true
    // On by default, also without the replay that it belongs to.
    sessionReplayConfig.captureLogcat = false
    addBeforeSend { it.onlyOurs() }
}

/**
 * A setting on PostHog's website can turn on events of its own, such as crashes, and the message of
 * a crash can repeat a task title.
 */
internal fun PostHogEvent.onlyOurs(): PostHogEvent? {
    if (event !in OwnNames.events) return null
    properties?.keys?.retainAll(OwnNames.properties + fromPostHog)
    return this
}
