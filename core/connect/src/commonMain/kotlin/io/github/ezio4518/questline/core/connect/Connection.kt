package io.github.ezio4518.questline.core.connect

import io.github.ezio4518.questline.core.model.InboxSource
import kotlin.jvm.JvmInline
import kotlinx.serialization.Serializable

/** As good as a password, so no text that is made of it may show it. */
@Serializable
@JvmInline
value class Secret(val value: String) {
    override fun toString() = "Secret"
}

/**
 * What the user typed.
 *
 * @property site only Jira asks for it, as for [email].
 */
@Serializable
data class Login(val token: Secret, val site: String = "", val email: String = "") {
    override fun toString() = "Login"
}

/**
 * A login that the other side accepted. It stays on this device: it is in no backup, no sync and no
 * export.
 *
 * @property account who the user is there, in the form that the [Connector] gives it. Items of
 * somebody else are never touched with this login.
 * @property name how the other side calls the user.
 * @property cloudId only for a Jira token with scopes, which works at another address.
 */
@Serializable
data class Connection(
    val source: InboxSource,
    val login: Login,
    val account: String,
    val name: String,
    val cloudId: String? = null
) {
    override fun toString() = "Connection($source)"
}

/** Port for the safe place of this device. */
interface ConnectionStore {
    /**
     * @return null when the place doesn't open at the moment. What can never be read again counts as
     * nothing, so that the user can connect anew.
     */
    suspend fun read(): List<Connection>?

    /** @return whether they were saved. An empty list needs no earlier read. */
    suspend fun write(connections: List<Connection>): Boolean
}
