package io.github.ezio4518.questline.panel

import android.app.ActivityManager
import android.content.Context
import io.github.ezio4518.questline.core.analytics.AnalyticsTracker
import io.github.ezio4518.questline.core.model.PanelProblem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Notices what ends the panel, and has it started again.
 *
 * @param onPermissionGone the windows are gone already, so the service has nothing left to do.
 */
internal class PanelGuard(
    private val context: Context,
    private val scope: CoroutineScope,
    private val care: PanelCareOnPhone,
    private val analytics: AnalyticsTracker,
    onPermissionGone: () -> Unit
) {
    private val life = panelLife(context)
    private val permission = PermissionWatch(context) {
        end(isPaused = false)
        onPermissionGone()
        report(PanelProblem.NOT_ALLOWED)
    }

    fun begin() {
        val userIsHere = appIsOnScreen()
        permission.start()
        PanelCheck.schedule(context)
        scope.launch {
            val problem = withContext(Dispatchers.IO) { life.begin(userIsHere) }
            // When the panel came back by itself, there is nothing that the user has to do.
            if (userIsHere && problem == PanelProblem.STOPPED) care.phoneStoppedIt()
            problem?.let(::report)
        }
    }

    /**
     * Without this call, the next start takes the end for a problem.
     *
     * @param isPaused we end the panel for everybody, and not the user.
     */
    fun end(isPaused: Boolean) {
        permission.stop()
        if (isPaused) life.pause() else life.end()
    }

    /** A service in the foreground alone has another number. */
    private fun appIsOnScreen(): Boolean {
        val state = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(state)
        return state.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
    }

    private fun report(problem: PanelProblem) {
        scope.launch { analytics.panelHasProblem(problem, care.health.value.brand) }
    }
}
