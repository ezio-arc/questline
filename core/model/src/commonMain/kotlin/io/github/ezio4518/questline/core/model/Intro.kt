package io.github.ezio4518.questline.core.model

/** The pages for a new user. */
enum class Intro {
    /** Nobody looked yet whether this user is new. */
    UNKNOWN,
    OPEN,
    DONE
}

/** One page each, in this order. No device shows all of them. */
enum class IntroStep {
    WELCOME,
    TIERS,
    PANEL,
    NOTCH,
    PUSHES,
    RHYTHM,

    /** What the phone has to allow. */
    PHONE,
    FIRST_TASK;

    companion object {
        val ON_PHONE: List<IntroStep> = entries - NOTCH
        val ON_MAC: List<IntroStep> = listOf(WELCOME, TIERS, NOTCH, PUSHES, RHYTHM, FIRST_TASK)
    }
}
