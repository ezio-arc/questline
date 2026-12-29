package io.github.ezio4518.questline

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleCallback
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class OneWindowTest {
    @get:Rule(order = 0)
    val data = SampleTasks()

    @get:Rule(order = 1)
    val app = createEmptyComposeRule()

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun startFromLauncher() = context.startActivity(
        context.packageManager.getLaunchIntentForPackage(context.packageName)
    )

    /** Android opens a second window when the first start was not one of the launcher. */
    @Test
    fun theLauncherOpensTheSameWindowAgain() {
        ActivityScenario.launch<MainActivity>(Intent(context, MainActivity::class.java)).use {
            app.waitForText("Submit visa form")
            var isBack = false
            it.onActivity { activity -> activity.addOnNewIntentListener { isBack = true } }

            startFromLauncher()
            app.waitUntil(5_000) { isBack }

            val manager = context.getSystemService(ActivityManager::class.java)
            assertEquals(listOf(1), manager.appTasks.map { it.taskInfo?.numActivities })
        }
    }

    @Test
    fun theLauncherOpensNoSecondWindowAboveAnotherScreen() {
        ActivityScenario.launch<MainActivity>(Intent(context, MainActivity::class.java)).use {
            app.waitForText("Submit visa form")
            it.onActivity { activity ->
                activity.startActivity(
                    Intent(activity, ShareActivity::class.java)
                        .setAction(Intent.ACTION_SEND)
                        .putExtra(Intent.EXTRA_TEXT, "Call the bank")
                )
            }
            app.waitForText("Call the bank")

            var hasSecondWindowEnded = false
            val stages = ActivityLifecycleMonitorRegistry.getInstance()
            val watch = ActivityLifecycleCallback { activity, stage ->
                if (activity is MainActivity &&
                    stage == Stage.DESTROYED
                ) {
                    hasSecondWindowEnded = true
                }
            }
            InstrumentationRegistry.getInstrumentation()
                .runOnMainSync { stages.addLifecycleCallback(watch) }

            startFromLauncher()
            app.waitUntil(5_000) { hasSecondWindowEnded }

            app.waitForText("Call the bank")
            val manager = context.getSystemService(ActivityManager::class.java)
            assertEquals(listOf(2), manager.appTasks.map { it.taskInfo?.numActivities })
        }
    }
}
