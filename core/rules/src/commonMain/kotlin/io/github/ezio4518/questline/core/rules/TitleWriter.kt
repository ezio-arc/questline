package io.github.ezio4518.questline.core.rules

/**
 * Port for the language model that is part of the device. What the user copied never leaves the
 * device for it.
 */
interface TitleWriter {
    /** @return null when there is no model, or when it can't read the [message]. */
    suspend fun titleFor(message: String): String?

    suspend fun model(): TitleModel

    /**
     * Joins a download that runs already. It goes on when nobody waits for it any more.
     *
     * @param onProgress in percent.
     * @return whether the model is there now.
     */
    suspend fun download(onProgress: (Int) -> Unit): Boolean

    /** The user wants no model for now. */
    suspend fun refuse()
}

/** Whether the device has a language model for titles. */
enum class TitleModel { NONE, DOWNLOADABLE, DOWNLOADING, READY }

/** @return [message] with the title of the model, or null when it gave none. */
suspend fun TitleWriter.betterTitle(message: CopiedMessage): CopiedMessage? =
    message.notes?.let { titleFor(it.cutTo(MAX_READ_BY_MODEL)) }?.let(message::titled)

/** A rough cut. The models count tokens, and the same length has more of them in Hindi. */
const val MAX_READ_BY_MODEL = 4000
