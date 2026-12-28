package io.github.ezio4518.questline.core.rules

/**
 * Port for the language model that is part of the device. What the user copied never leaves the
 * device for it.
 */
interface TitleWriter {
    /** @return null when there is no model, or when it can't read the [message]. */
    suspend fun titleFor(message: String): String?

    /** The device can have the model, but doesn't have it yet. */
    suspend fun needsDownload(): Boolean

    /**
     * Goes on when nobody waits for it any more.
     *
     * @return whether the model is there now.
     */
    suspend fun download(): Boolean
}

/** All that a model has room for, with space left for its answer. */
const val MAX_READ_BY_MODEL = 4000
