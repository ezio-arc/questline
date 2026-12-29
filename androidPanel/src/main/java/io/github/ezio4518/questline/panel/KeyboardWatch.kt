package io.github.ezio4518.questline.panel

/** So many looks without an answer mean that this phone never gives one. */
private const val TRIES = 5

/**
 * Knows how much of the screen the keyboard covers, without being in the way of it.
 *
 * Android tells a window without focus about the keyboard only when the keyboard lies above it.
 * Then the keyboard also lies above the popups of the app that the user types in, and hides them.
 * So [needsInsets] ends as soon as the metrics of the screen show the keyboard, and from then on
 * this looks there by itself.
 *
 * @param heightInMetrics what the metrics say now, or 0 for no keyboard.
 * @param lookLater has to call [look] after a moment.
 * @param stopLooking takes back what [lookLater] asked for.
 */
internal class KeyboardWatch(
    private val heightInMetrics: () -> Int,
    private val lookLater: () -> Unit,
    private val stopLooking: () -> Unit,
    private val onChange: () -> Unit
) {
    private var isSeenInMetrics = false
    private var triesLeft = 0

    var isOpen = false
        private set

    /** In pixels from the bottom of the screen, or 0 while the metrics don't show a keyboard. */
    var height = 0
        private set

    val needsInsets: Boolean get() = !isSeenInMetrics

    fun onInsets(isVisible: Boolean) {
        // Without the insets of the keyboard, they always say that it is closed.
        if (isSeenInMetrics || isVisible == isOpen) return
        isOpen = isVisible
        if (isVisible) startLooking() else stopLooking()
        if (!isSeenInMetrics) onChange()
    }

    fun look() {
        val now = heightInMetrics()
        when {
            now > 0 -> {
                val isNews = !isSeenInMetrics || now != height
                isSeenInMetrics = true
                height = now
                if (isNews) onChange()
                lookLater()
            }

            isSeenInMetrics -> {
                stop()
                onChange()
            }

            // The insets stay in charge.
            --triesLeft > 0 -> lookLater()
        }
    }

    /** Nobody types while the screen is off. */
    fun pause() = stopLooking()

    fun resume() {
        if (isOpen) startLooking()
    }

    fun stop() {
        stopLooking()
        isSeenInMetrics = false
        isOpen = false
        height = 0
    }

    private fun startLooking() {
        triesLeft = TRIES
        look()
    }
}
