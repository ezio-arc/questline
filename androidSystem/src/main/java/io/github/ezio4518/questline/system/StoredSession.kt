package io.github.ezio4518.questline.system

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import io.github.ezio4518.questline.core.sync.Session
import io.github.ezio4518.questline.core.sync.SessionLockedException
import io.github.ezio4518.questline.core.sync.SessionStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** The backup rules of the app leave this file out. */
private const val FILE = "account"
private const val KEY = "account"

/** The login, encrypted. Without its key the user is signed out, and signs in again. */
class StoredSession internal constructor(
    private val prefs: () -> SharedPreferences,
    private val lock: TextLock,
    name: String
) : SessionStore {
    /** What an older version wrote. The first read turns it into the locked one. */
    private val oldName = name
    private val lockedName = "locked_$name"
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * @param name for the login alone, so that two servers never share one.
     * @param key a test needs another one, because the Keystore is the same for the real app.
     */
    constructor(context: Context, name: String, key: String = KEY) :
        this({ context.getSharedPreferences(FILE, Context.MODE_PRIVATE) }, KeystoreLock(key), name)

    override suspend fun read(): Session? = withContext(Dispatchers.IO) {
        val old = prefs().getString(oldName, null)
        try {
            if (old != null) renew(old) else prefs().getString(lockedName, null)?.let(::open)
        } catch (_: LockRefusedException) {
            throw SessionLockedException()
        }
    }

    override suspend fun write(session: Session?) = withContext(Dispatchers.IO) {
        // When the phone can't encrypt it, the login only lasts until the app ends.
        save(session?.let { lock.close(json.encodeToString(it)) })
    }

    private fun renew(old: String): Session? {
        val session = decode(old)
        val locked = session?.let { lock.close(old) }
        // Otherwise it waits for the next start, because the user has to stay signed in.
        if (session == null || locked != null) save(locked)
        return session
    }

    private fun open(locked: String): Session? = lock.open(locked)?.let(::decode)

    private fun decode(text: String): Session? = try {
        json.decodeFromString<Session>(text)
    } catch (_: SerializationException) {
        // The user can sign in again, but not repair this.
        null
    }

    private fun save(locked: String?) = prefs().edit(commit = true) {
        putString(lockedName, locked)
        remove(oldName)
    }
}
