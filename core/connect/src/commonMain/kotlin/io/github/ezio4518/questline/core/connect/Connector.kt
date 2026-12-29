package io.github.ezio4518.questline.core.connect

import io.github.ezio4518.questline.core.model.InboxItem
import io.github.ezio4518.questline.core.model.InboxItemId
import io.github.ezio4518.questline.core.model.InboxSource
import kotlin.time.Instant

/**
 * @property needsUser it stays until the user connects again.
 * @property endsLook every further question would get the same answer, whatever it is about.
 */
enum class ConnectProblem(val needsUser: Boolean = false, val endsLook: Boolean = false) {
    /** Jira only. There is no such site. */
    WRONG_SITE,

    /** Jira only. The site has another name now, and the token isn't sent on to that one. */
    MOVED(needsUser = true, endsLook = true),

    /** Wrong, expired or taken back. The other side doesn't say which. */
    WRONG_TOKEN(needsUser = true, endsLook = true),

    /** The token is fine but may not read this. */
    NOT_ALLOWED(needsUser = true),
    OFFLINE(endsLook = true),

    /** Too many questions. */
    BUSY(endsLook = true),

    /** The other side has a problem of its own, which can be about one item only. */
    DOWN,

    /** The safe place of this device refused. */
    NOT_SAVED,

    /** The list was read, but the service didn't answer for each item that isn't in it any more. */
    SOME_ITEMS,
    OTHER
}

class ConnectException(val problem: ConnectProblem, cause: Throwable? = null) :
    Exception(problem.name, cause)

/** What became of an item that isn't in the list of open ones any more. */
sealed interface Outcome {
    data object StillOpen : Outcome

    /**
     * The user has done it, or it is over.
     *
     * @property at when that was. Null when the other side doesn't say.
     */
    data class Done(val at: Instant? = null) : Outcome

    /** It goes on, but without this user, or where nobody can finish it any more. */
    data object NotMine : Outcome

    /** The other side doesn't tell. A missing item and a missing permission look the same. */
    data object Unknown : Outcome
}

/**
 * How an older app named what it saved for a login.
 *
 * @property newId the id that an item has now.
 */
class OldNames(val account: String, val newId: (InboxItemId) -> InboxItemId)

/** One service with things that wait for the user. Every function can throw [ConnectException]. */
interface Connector {
    val source: InboxSource

    /** Checks [login] against the service. */
    suspend fun connect(login: Login): Connection

    /** [connection] as [connect] would give it now. An older app can have saved another account. */
    suspend fun renewed(connection: Connection): Connection = connection

    /** Null when no app ever used other names for [connection]. */
    fun oldNames(connection: Connection): OldNames? = null

    /** What is open for the user. It can miss some, so that one is missing here proves nothing. */
    suspend fun openItems(connection: Connection): List<InboxItem>

    suspend fun outcomeOf(item: InboxItem, connection: Connection): Outcome
}
