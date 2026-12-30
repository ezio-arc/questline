package io.github.ezio4518.questline.core.model

/**
 * What holds the edge panel back.
 *
 * @property isAllowed whether it may lie above other apps.
 * @property isSpared whether the battery saver leaves the app alone.
 * @property wasStopped whether the phone ended the panel, and only opening the app brought it back.
 * @property isBeingFixed whether the user went to the settings of the phone. Not each of them can be
 * read back, so the steps stay in sight.
 * @property isFoundByTouch whether TalkBack or the like is on. The handle is as wide as it gets then.
 * @property isPaused whether we turned it off for everybody.
 */
data class PanelHealth(
    val isAllowed: Boolean = true,
    val isSpared: Boolean = true,
    val wasStopped: Boolean = false,
    val brand: PhoneBrand = PhoneBrand.OTHER,
    val isPaused: Boolean = false,
    val isBeingFixed: Boolean = false,
    val isFoundByTouch: Boolean = false
) {
    /** Whether to show what the user can change on the phone, so that it leaves the panel alone. */
    val needsSteps: Boolean get() = wasStopped || isBeingFixed || !isSpared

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

    /** Somebody ended the app by hand in the settings of the phone. */
    ENDED_BY_USER,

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
