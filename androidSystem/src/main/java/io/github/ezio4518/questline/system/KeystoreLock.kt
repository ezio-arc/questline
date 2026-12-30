package io.github.ezio4518.questline.system

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import java.security.GeneralSecurityException
import java.security.InvalidKeyException
import java.security.KeyStore
import java.security.ProviderException
import java.security.UnrecoverableKeyException
import java.util.Base64
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val KEYSTORE = "AndroidKeyStore"
private const val CIPHER = "AES/GCM/NoPadding"
private const val TAG_BITS = 128
private const val IV_BYTES = 12

/** Encrypts a text, so that nobody can read it outside of this app. */
internal interface TextLock {
    /** @return null when the phone can't do it. */
    fun close(text: String): String?

    /**
     * @return null when nobody can ever open it again, because the key is another one or the text is
     * damaged.
     * @throws LockRefusedException when the phone refuses, which can be over at the next try.
     */
    fun open(locked: String): String?
}

internal class LockRefusedException(cause: Exception) : Exception(cause)

/**
 * A key that never leaves the Keystore of this phone.
 *
 * @param key its name. Each file needs one of its own, because [close] replaces a key that is broken.
 */
internal class KeystoreLock(private val key: String) : TextLock {
    private val store get() = KeyStore.getInstance(KEYSTORE).apply { load(null) }

    override fun close(text: String): String? = try {
        asking {
            try {
                encrypt(text)
            } catch (_: InvalidKeyException) {
                encryptAnew(text)
            } catch (_: UnrecoverableKeyException) {
                encryptAnew(text)
            }
        }
    } catch (_: LockRefusedException) {
        null
    }

    override fun open(locked: String): String? = asking { unlessLost { decrypt(locked) } }

    private fun encrypt(text: String): String {
        val cipher = Cipher.getInstance(CIPHER)
        cipher.init(Cipher.ENCRYPT_MODE, storedKey() ?: newKey())
        return Base64.getEncoder().encodeToString(cipher.iv + cipher.doFinal(text.toByteArray()))
    }

    private fun encryptAnew(text: String): String {
        store.deleteEntry(key)
        return encrypt(text)
    }

    private fun decrypt(locked: String): String? {
        val key = storedKey() ?: return null
        val bytes = Base64.getDecoder().decode(locked)
        val cipher = Cipher.getInstance(CIPHER)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, bytes, 0, IV_BYTES))
        return String(cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES))
    }

    private fun storedKey() = store.getKey(key, null) as? SecretKey

    private fun newKey(): SecretKey {
        val purposes = KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        val spec = KeyGenParameterSpec.Builder(key, purposes)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
            .apply { init(spec) }.generateKey()
    }
}

private fun <T> asking(block: () -> T): T = try {
    block()
} catch (e: GeneralSecurityException) {
    throw LockRefusedException(e)
} catch (e: ProviderException) {
    throw LockRefusedException(e)
}

private fun <T> unlessLost(block: () -> T): T? = try {
    block()
} catch (_: AEADBadTagException) {
    null
} catch (_: KeyPermanentlyInvalidatedException) {
    null
} catch (_: IllegalArgumentException) {
    null
}
