package io.github.ezio4518.questline.core.model

/** The pages for a new user. */
enum class Intro {
    /** Nobody looked yet whether this user is new. */
    UNKNOWN,
    OPEN,
    DONE,

    /** From Settings, by somebody who knows the app. */
    OPEN_AGAIN;

    val isOpen: Boolean get() = this == OPEN || this == OPEN_AGAIN
}

/** One page each, in this order. No device shows all of them. */
enum class IntroStep {
    WELCOME,
    TIERS,
    PANEL,
    NOTCH,
    PUSHES,
    RHYTHM,

    /** What the device has to allow. */
    PHONE,
    FIRST_TASK;

    companion object {
        val ON_PHONE: List<IntroStep> = entries - NOTCH
        val ON_MAC: List<IntroStep> = entries - PANEL
    }
}
