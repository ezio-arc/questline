package io.github.ezio4518.questline.core.words

import io.github.ezio4518.questline.core.model.InboxSource

/** The texts of the Inbox. They are plain in every wording mode. */
object InboxTexts {
    const val TITLE = "Inbox"
    const val DETAIL = "What waits for you in other apps. Nothing gets into your day by itself."
    const val EMPTY = "Nothing waits for you."
    const val NOT_CONNECTED =
        "Connect a service in the settings, and what waits for you there shows up here."
    const val OPEN_SETTINGS = "Open settings"
    const val TO_TODAY = "Today"
    const val TO_VAULT = "Vault"
    const val DISMISS = "Dismiss"

    /** The tags of a pull request. They are stored with the item. */
    const val REVIEW = "Review"
    const val OWN_PULL_REQUEST = "My PR"

    /** @param key how the service calls the item, because a title can be long. */
    fun dismissed(key: String): String = "Dismissed $key"

    /** For TalkBack, because every row has the same buttons. */
    fun actionFor(action: String, title: String): String = "$action: $title"

    fun openIn(source: InboxSource): String = "Open in ${source.text}"

    fun needsCare(source: InboxSource): String = "${source.text} needs reconnecting"
}

val InboxSource.text: String
    get() = when (this) {
        InboxSource.JIRA -> "Jira"
        InboxSource.GITHUB -> "GitHub"
    }
