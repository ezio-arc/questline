package io.github.ezio4518.questline.system

import android.app.Activity
import android.app.Application
import android.os.Bundle
import io.github.ezio4518.questline.core.notices.AppInFront
import java.util.concurrent.atomic.AtomicInteger

/** The edge panel is no activity, so it doesn't count. */
class AppOnScreen :
    AppInFront,
    Application.ActivityLifecycleCallbacks {
    private val started = AtomicInteger()

    override fun isSeen(): Boolean = started.get() > 0

    override fun onActivityStarted(activity: Activity) {
        started.incrementAndGet()
    }

    override fun onActivityStopped(activity: Activity) {
        started.decrementAndGet()
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit

    override fun onActivityResumed(activity: Activity) = Unit

    override fun onActivityPaused(activity: Activity) = Unit

    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

    override fun onActivityDestroyed(activity: Activity) = Unit
}
