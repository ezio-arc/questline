package io.github.ezio4518.questline.mac

import io.github.ezio4518.questline.core.logging.Logger
import io.github.ezio4518.questline.core.sync.Session
import io.github.ezio4518.questline.core.sync.SessionLockedException
import io.github.ezio4518.questline.core.sync.SessionStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

internal class SessionInKeychain(logger: Logger, name: String) : SessionStore {
    private val item = KeychainItem(logger, account = name)
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun read(): Session? = withContext(Dispatchers.IO) {
        try {
            item.find()?.let { json.decodeFromString<Session>(it) }
        } catch (_: SerializationException) {
            // The user can sign in again, but not repair this.
            null
        } catch (_: KeychainRefusedException) {
            throw SessionLockedException()
        }
    }

    override suspend fun write(session: Session?) = withContext(Dispatchers.IO) {
        if (session == null) item.remove() else item.save(json.encodeToString(session))
        Unit
    }
}
