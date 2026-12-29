package io.github.ezio4518.questline.core.words

/** The texts below a form that a copied message filled. They are the same in every wording. */
object CopiedTexts {
    const val NOTHING_COPIED = "There is no text in what you copied"
    const val TITLES_BY_AI = "Let AI on this phone write the title"
    const val NOT_NOW = "Not now"
    const val ABOUT_THE_MODEL =
        "This downloads a model once, which can be large. Your messages stay on the phone."
    const val DOWNLOAD_FAILED = "The download didn't work. Check the free space and the connection."

    /** @param percent null while nobody knows. */
    fun downloading(percent: Int?): String =
        "Downloading the model…" + percent?.let { " $it%" }.orEmpty()
}
