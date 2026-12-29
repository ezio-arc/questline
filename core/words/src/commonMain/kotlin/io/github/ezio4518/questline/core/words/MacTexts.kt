package io.github.ezio4518.questline.core.words

/** The texts that only the Mac app has. They are plain in every wording mode. */
object MacTexts {
    const val OPEN = "Open Questline"
    const val ADD_COPIED = "New task from what I copied"
    const val SETTINGS = "Settings…"
    const val HIDE = "Hide Questline"
    const val QUIT = "Quit Questline"
    const val TASKS = "Tasks"
    const val ADD = "New task"
    const val WINDOW = "Window"
    const val CLOSE = "Close"
    const val MINIMIZE = "Minimize"

    const val SHOWS_DAY = "Show my day beside the notch"
    const val SHOWS_DAY_DETAIL = "How much of today is done, and the next meeting"
    const val IN_FULL_SCREEN = "Open in full-screen apps too"
    const val IN_FULL_SCREEN_DETAIL = "Otherwise only ⌃⌥Q opens it there"
    const val AT_LOGIN = "Start with the Mac"
    const val AT_LOGIN_DETAIL = "Without it, no reminder rings after a restart"

    fun openPanel(hasNotch: Boolean): String = if (hasNotch) "Open the notch" else "Open my day"

    /** The heading of the settings that only a Mac has. */
    fun settings(hasNotch: Boolean): String = if (hasNotch) "Notch" else "This Mac"
}
