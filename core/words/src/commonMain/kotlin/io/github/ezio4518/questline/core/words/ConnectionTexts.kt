package io.github.ezio4518.questline.core.words

import io.github.ezio4518.questline.core.model.InboxSource

/** The texts around the logins to other services. They are plain in every wording mode. */
object ConnectionTexts {
    const val TITLE = "Connections"
    const val CONNECT = "Connect"
    const val CONNECT_AGAIN = "Connect again"
    const val CONNECTING = "Checking…"
    const val DISCONNECT = "Disconnect"
    const val SITE = "Site address"
    const val SITE_EXAMPLE = "acme.atlassian.net"
    const val EMAIL = "Email"
    const val TOKEN = "Token"
    const val OPEN_PAGE = "Open the page"
    const val STAYS_HERE =
        "The token stays on this device. What it finds shows on all your devices."
    const val UPDATE_FIRST =
        "Update Questline on your other devices first. An older one stops its sync until you do."

    const val WRONG_SITE =
        "There is no Jira at this address. It looks like $SITE_EXAMPLE, also when your company " +
            "uses a domain of its own."
    const val MOVED =
        "This site has a new address. Open Jira in the browser, and connect with the address " +
            "that you see there."
    const val WRONG_TOKEN = "This token doesn't work. Check that you copied all of it."
    const val WRONG_LOGIN = "The email and the token don't fit together, or the token has ended."
    const val ENDED = "The token has ended or was taken back. Connect again with a new one."
    const val OFFLINE = "No connection. Try again when you are online."
    const val OFFLINE_NOW = "No connection. Questline tries again by itself."
    const val BUSY = "The service is busy. Try again in a few minutes."
    const val NOT_SAVED = "This device couldn't store the token safely, so nothing was connected."
    const val NOT_DISCONNECTED =
        "The token couldn't be removed from this device. Please try again."
    const val SOME_ITEMS =
        "Some items couldn't be checked, so Questline can't tell yet whether they are done. It " +
            "tries again by itself."
    const val FAILED = "That didn't work. Please try again."
    const val FAILED_NOW = "The last look didn't work. Questline tries again by itself."

    fun connectTo(source: InboxSource): String = "Connect ${source.text}"

    fun connectedAs(name: String): String = "Connected as $name"

    fun offer(source: InboxSource): String = when (source) {
        InboxSource.JIRA -> "Your open issues in the Inbox"
        InboxSource.GITHUB -> "Reviews that wait for you, and your open pull requests"
    }

    fun disconnectQuestion(source: InboxSource): String =
        "The token is removed from this device, and what still waits from ${source.text} leaves " +
            "the Inbox. Your tasks stay. To end the token everywhere, delete it in ${source.text}."

    /** How to get a token, one thing to do in each line. */
    fun steps(source: InboxSource): List<String> = when (source) {
        InboxSource.JIRA -> listOf(
            "Open this page and sign in as you do for Jira.",
            "Choose \"Create API token with scopes\", then a day when it ends, then Jira.",
            "Pick the scopes read:jira-work and read:jira-user.",
            "Copy the token and paste it here."
        )

        InboxSource.GITHUB -> listOf(
            "Open this page. The permission \"Pull requests: read\" is chosen already.",
            "Resource owner: you, or your organization for its repositories.",
            "Repository access: all repositories, or only some.",
            "Generate the token, copy it and paste it here."
        )
    }

    fun tokenPage(source: InboxSource): String = when (source) {
        InboxSource.JIRA -> "https://id.atlassian.com/manage-profile/security/api-tokens"
        InboxSource.GITHUB ->
            "https://github.com/settings/personal-access-tokens/new" +
                "?name=Questline&expires_in=365&pull_requests=read"
    }

    fun notAllowed(source: InboxSource): String = when (source) {
        InboxSource.JIRA ->
            "The token may not read your issues. It needs read:jira-work and read:jira-user."

        InboxSource.GITHUB ->
            "The token may not read pull requests, or an owner of the organization has to " +
                "approve it first."
    }

    /** What nobody can find out from the outside, so it is said before. */
    fun hint(source: InboxSource): String? = when (source) {
        InboxSource.JIRA -> null
        InboxSource.GITHUB ->
            "Only github.com works, not a GitHub server of your company. An organization may " +
                "have to approve the token. Until then, you only see public repositories."
    }
}
