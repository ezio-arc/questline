package io.github.ezio4518.questline.system

import android.annotation.SuppressLint
import android.content.Context
import io.github.ezio4518.questline.core.connect.Connection
import io.github.ezio4518.questline.core.connect.ConnectionStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** The backup rules of the app leave this file out. */
private const val FILE = "connections"
private const val CONNECTIONS = "connections"
private const val KEY = "connections"

/** Encrypted, because these open more than Questline. */
class StoredConnections(private val context: Context) : ConnectionStore {
    private val prefs get() = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    private val lock: TextLock = KeystoreLock(KEY)
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun read(): List<Connection>? = withContext(Dispatchers.IO) {
        try {
            prefs.getString(CONNECTIONS, null)?.let(lock::open)
                ?.let { json.decodeFromString<List<Connection>>(it) }.orEmpty()
        } catch (_: LockRefusedException) {
            null
        } catch (_: SerializationException) {
            // The user can connect anew, but not repair this.
            emptyList()
        }
    }

    override suspend fun write(connections: List<Connection>): Boolean =
        withContext(Dispatchers.IO) {
            if (connections.isEmpty()) {
                save(null)
            } else {
                lock.close(json.encodeToString(connections))?.let(::save) ?: false
            }
        }

    // The edit of KTX doesn't tell whether the disk took it.
    @SuppressLint("UseKtx")
    private fun save(text: String?): Boolean = prefs.edit().putString(CONNECTIONS, text).commit()
}
