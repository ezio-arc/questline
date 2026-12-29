package io.github.ezio4518.questline.system

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.core.content.edit
import io.github.ezio4518.questline.core.connect.Connection
import io.github.ezio4518.questline.core.connect.ConnectionStore
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.ProviderException
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/** The backup rules of the app leave this file out. */
private const val FILE = "connections"
private const val CONNECTIONS = "connections"

private const val KEYSTORE = "AndroidKeyStore"
private const val KEY = "connections"
private const val CIPHER = "AES/GCM/NoPadding"
private const val TAG_BITS = 128
private const val IV_BYTES = 12

/** Encrypted with a key that never leaves the Keystore, because these open more than Questline. */
class StoredConnections(private val context: Context) : ConnectionStore {
    private val prefs get() = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    // Without the key, for example after a restore, the user has to connect again.
    override suspend fun read(): List<Connection> = withContext(Dispatchers.IO) {
        safely {
            prefs.getString(CONNECTIONS, null)
                ?.let { json.decodeFromString<List<Connection>>(decrypt(it)) }
        }.orEmpty()
    }

    override suspend fun write(connections: List<Connection>): Boolean =
        withContext(Dispatchers.IO) {
            safely {
                val text = connections.takeIf { it.isNotEmpty() }
                    ?.let { encrypt(json.encodeToString(it)) }
                prefs.edit(commit = true) { putString(CONNECTIONS, text) }
                true
            } ?: false
        }

    private fun encrypt(text: String): String {
        val cipher = Cipher.getInstance(CIPHER)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        return Base64.getEncoder().encodeToString(cipher.iv + cipher.doFinal(text.toByteArray()))
    }

    private fun decrypt(stored: String): String {
        val bytes = Base64.getDecoder().decode(stored)
        val cipher = Cipher.getInstance(CIPHER)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, bytes, 0, IV_BYTES))
        return String(cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES))
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        return store.getKey(KEY, null) as? SecretKey ?: newKey()
    }

    private fun newKey(): SecretKey {
        val purposes = KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        val spec = KeyGenParameterSpec.Builder(KEY, purposes)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
            .apply { init(spec) }.generateKey()
    }
}

/** Null when the Keystore of this phone refuses, or when what is stored can't be read any more. */
private fun <T> safely(block: () -> T): T? = try {
    block()
} catch (_: GeneralSecurityException) {
    null
} catch (_: ProviderException) {
    null
} catch (_: IllegalArgumentException) {
    null
}
