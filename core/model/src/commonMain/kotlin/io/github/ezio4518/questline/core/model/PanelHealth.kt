package io.github.ezio4518.questline.core.model

/**
 * What holds the edge panel back.
 *
 * @property isAllowed whether it may lie above other apps.
 * @property isSpared whether the battery saver leaves the app alone.
 * @property wasStopped whether the phone ended the panel, and only opening the app brought it back.
 * @property isPaused whether we turned it off for everybody.
 */
data class PanelHealth(
    val isAllowed: Boolean = true,
    val isSpared: Boolean = true,
    val wasStopped: Boolean = false,
    val brand: PhoneBrand = PhoneBrand.OTHER,
    val isPaused: Boolean = false
) {
    /** What the user has to know, or null. They can do something about all but [PanelProblem.PAUSED]. */
    fun problem(settings: PanelSettings): PanelProblem? = when {
        !settings.isOn -> null
        isPaused -> PanelProblem.PAUSED
        !isAllowed -> PanelProblem.NOT_ALLOWED
        wasStopped -> PanelProblem.STOPPED
        else -> null
    }
}

enum class PanelProblem {
    NOT_ALLOWED,
    STOPPED,

    /** The app itself failed. */
    CRASHED,

    /** Android didn't let it start again in the background. */
    START_REFUSED,

    /** We turned it off for everybody. */
    PAUSED
}

/** Brands that end apps in the background, each with a setting of its own against it. */
enum class PhoneBrand(private vararg val makers: String) {
    XIAOMI("xiaomi", "redmi", "poco"),
    OPPO("oppo", "realme", "oneplus"),
    VIVO("vivo", "iqoo"),
    SAMSUNG("samsung"),
    OTHER;

    companion object {
        fun of(maker: String): PhoneBrand = entries.find { maker.lowercase() in it.makers } ?: OTHER
    }
}
