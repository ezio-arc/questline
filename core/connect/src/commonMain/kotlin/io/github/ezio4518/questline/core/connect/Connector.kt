package io.github.ezio4518.questline.core.connect

import io.github.ezio4518.questline.core.model.InboxItem
import io.github.ezio4518.questline.core.model.InboxSource

enum class ConnectProblem {
    /** Jira only. There is no such site. */
    WRONG_SITE,

    /** Wrong, expired or taken back. The other side doesn't say which. */
    WRONG_TOKEN,

    /** The token is fine but may not read this. */
    NOT_ALLOWED,
    OFFLINE,

    /** Too many questions, or the other side has a problem of its own. */
    BUSY,

    /** The safe place of this device didn't take the token. */
    NOT_SAVED,
    OTHER
}

class ConnectException(val problem: ConnectProblem, cause: Throwable? = null) :
    Exception(problem.name, cause)

/** What became of an item that isn't in the list of open ones any more. */
enum class Outcome {
    STILL_OPEN,

    /** The user has done it, or it is over. */
    DONE,

    /** It goes on, but without this user. */
    NOT_MINE,

    /** The other side doesn't tell. A missing item and a missing permission look the same. */
    UNKNOWN
}

/** One service with things that wait for the user. Every function can throw [ConnectException]. */
interface Connector {
    val source: InboxSource

    /** Checks [login] against the service. */
    suspend fun connect(login: Login): Connection

    /** What is open for the user. It can miss some, so that one is missing here proves nothing. */
    suspend fun openItems(connection: Connection): List<InboxItem>

    suspend fun outcomeOf(item: InboxItem, connection: Connection): Outcome
}
