package io.github.ezio4518.questline.core.model

/** What the user has to do before a new version of the app can go on the device. */
enum class UpdateStep {
    /** Android lets an app install something only after the user allowed it once. */
    ALLOW,

    /** Android wants an answer for this version. Before Android 12 it always does. */
    CONFIRM,

    /** The app may not write where it is, as in the Downloads folder of a Mac. */
    BY_HAND
}
