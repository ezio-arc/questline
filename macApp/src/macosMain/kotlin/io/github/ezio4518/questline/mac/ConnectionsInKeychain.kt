package io.github.ezio4518.questline.mac

import io.github.ezio4518.questline.core.connect.Connection
import io.github.ezio4518.questline.core.connect.ConnectionStore
import io.github.ezio4518.questline.core.logging.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

internal class ConnectionsInKeychain(logger: Logger) : ConnectionStore {
    private val item = KeychainItem(logger, account = "connections")
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun read(): List<Connection> = withContext(Dispatchers.IO) {
        try {
            item.find()?.let { json.decodeFromString<List<Connection>>(it) }.orEmpty()
        } catch (_: SerializationException) {
            // The user can connect again, but not repair this.
            emptyList()
        } catch (_: KeychainRefusedException) {
            emptyList()
        }
    }

    override suspend fun write(connections: List<Connection>): Boolean =
        withContext(Dispatchers.IO) {
            if (connections.isEmpty()) {
                item.remove()
            } else {
                item.save(json.encodeToString(connections))
            }
        }
}
