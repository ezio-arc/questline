package io.github.ezio4518.questline.benchmark

import android.content.Intent
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until

internal const val APP = "io.github.ezio4518.questline"
private const val WAIT_MS = 5_000L

/** Every later start waits this long for pages that don't come any more. */
private const val INTRO_WAIT_MS = 1_000L
private const val SWIPE_STEPS = 15

private const val FIRST_TASK = "Gym"

/** Together with the first one, as many as a usual day has. An empty panel is faster to draw. */
private val TASKS = listOf(
    "Call the bank",
    "Plan the week",
    "Order protein",
    "Answer the landlord",
    "Water the plants",
    "Read two chapters",
    "Book the dentist",
    "Clean the desk",
    "Buy a gift"
)

/** The panel is off in a new app, so this turns it on the way a user does. */
internal fun MacrobenchmarkScope.turnPanelOn() {
    device.executeShellCommand("appops set $APP SYSTEM_ALERT_WINDOW allow")
    startOnToday()
    find(By.text("Settings")).click()
    // Today has a list too, which is still there while the tabs change.
    find(By.text("Behaviour"))
    val list = find(By.scrollable(true))
    val text = checkNotNull(list.scrollUntil(Direction.DOWN, Until.findObject(SWITCH)))
    val isOn = generateSequence(text) { it.parent }.any { it.isChecked }
    if (!isOn) text.click()
    find(HANDLE)
    device.pressHome()
}

/** Opens the app as somebody has it who uses it: after the pages of the first start, on a full day. */
internal fun MacrobenchmarkScope.startOnToday() {
    startActivityAndWait()
    val start = device.wait(Until.findObject(By.text("Start without an account")), INTRO_WAIT_MS)
    if (start != null) {
        start.click()
        leaveIntro()
        TASKS.forEach(::share)
        startActivityAndWait()
    }
    waitForToday()
}

internal fun MacrobenchmarkScope.waitForToday() {
    find(By.text(FIRST_TASK))
}

private fun MacrobenchmarkScope.leaveIntro() {
    listOf("Skip", "Next", "Next").forEach(::tapButton)
    find(By.clazz("android.widget.EditText")).text = FIRST_TASK
    tapButton("Start")
    waitForToday()
}

/** The way another app sends a text, because it needs no typing. */
private fun MacrobenchmarkScope.share(title: String) {
    startActivityAndWait(
        Intent(Intent.ACTION_SEND)
            .setClassName(APP, "$APP.ShareActivity")
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, title)
    )
    tapButton("Add")
    check(device.wait(Until.gone(BUTTON_ADD), WAIT_MS)) { "$title is not saved" }
}

private fun MacrobenchmarkScope.tapButton(text: String) {
    find(By.text(text).enabled(true)).click()
    device.waitForIdle()
}

private fun MacrobenchmarkScope.find(what: BySelector): UiObject2 =
    checkNotNull(device.wait(Until.findObject(what), WAIT_MS)) { "Not on the screen: $what" }

/** With the finger on the handle, as a user does it. */
internal fun MacrobenchmarkScope.pullPanelOut() {
    val handle = find(HANDLE).visibleCenter
    device.swipe(handle.x, handle.y, device.displayWidth / 2, handle.y, SWIPE_STEPS)
    find(ADD)
}

internal fun MacrobenchmarkScope.closePanel() {
    device.pressBack()
    device.wait(Until.gone(ADD), WAIT_MS)
}

private val HANDLE = By.pkg(APP).desc("Open the edge panel")
private val BUTTON_ADD = By.pkg(APP).text("Add")
private val SWITCH = By.textStartsWith("Your day beside")
private val ADD = By.pkg(APP).text("Add a quest…")
