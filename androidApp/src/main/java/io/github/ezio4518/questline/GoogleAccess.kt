package io.github.ezio4518.questline

import android.app.Activity
import android.content.MutableContextWrapper
import android.util.Base64
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.Credential
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.PasswordCredential
import androidx.credentials.PublicKeyCredential
import androidx.credentials.exceptions.ClearCredentialException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import io.github.ezio4518.questline.core.logging.Logger
import io.github.ezio4518.questline.core.logging.error
import io.github.ezio4518.questline.core.logging.warn
import io.github.ezio4518.questline.core.sync.GoogleProof
import io.github.ezio4518.questline.feature.settings.GoogleAnswer
import io.github.ezio4518.questline.feature.settings.GoogleLogin
import java.security.MessageDigest
import java.security.SecureRandom

private const val NONCE_BYTES = 32

private enum class GoogleEvent {
    GOOGLE_SIGN_IN_FAILED,
    GOOGLE_SIGN_IN_CANCELLED,
    GOOGLE_CREDENTIAL_UNKNOWN,
    GOOGLE_ACCOUNT_NOT_FORGOTTEN
}

private enum class GoogleField { STATUS, KIND }

private enum class CredentialKind { PASSWORD, PASSKEY, CUSTOM, OTHER }

/** Google's own sheet for choosing an account. Only an activity can show it. */
internal class GoogleAccess(private val activity: Activity, private val logger: Logger) :
    GoogleLogin {
    override suspend fun ask(): GoogleAnswer {
        val nonce = newNonce()
        // Google gets the hash and the server the nonce itself, so a stolen token is no use alone.
        val option = GetSignInWithGoogleOption.Builder(GOOGLE_WEB_CLIENT)
            .setNonce(nonce.sha256())
            .build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        // Android keeps the context after the answer, and with it an activity that is long gone.
        val window = MutableContextWrapper(activity)
        return try {
            CredentialManager.create(activity).getCredential(window, request).credential
                .toAnswer(nonce)
        } catch (e: GetCredentialCancellationException) {
            cancelled(e)
        } catch (_: NoCredentialException) {
            GoogleAnswer.Unavailable
        } catch (_: GetCredentialProviderConfigurationException) {
            GoogleAnswer.Unavailable
        } catch (e: GetCredentialException) {
            failed(e)
        } catch (e: GoogleIdTokenParsingException) {
            failed(e)
        } finally {
            window.baseContext = activity.applicationContext
        }
    }

    override suspend fun forget() {
        try {
            CredentialManager.create(activity).clearCredentialState(ClearCredentialStateRequest())
        } catch (e: ClearCredentialException) {
            logger.warn(GoogleEvent.GOOGLE_ACCOUNT_NOT_FORGOTTEN, e)
        }
    }

    private fun Credential.toAnswer(nonce: String): GoogleAnswer {
        val isGoogle = this is CustomCredential &&
            type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        if (!isGoogle) {
            logger.error(GoogleEvent.GOOGLE_CREDENTIAL_UNKNOWN) { put(GoogleField.KIND, kind) }
            return GoogleAnswer.Failed
        }
        val token = GoogleIdTokenCredential.createFrom(data).idToken
        return GoogleAnswer.Proof(GoogleProof.Token(token, nonce))
    }

    /** Google also calls it a cancellation when its setup is wrong, and then it gives a number. */
    private fun cancelled(cause: GetCredentialCancellationException): GoogleAnswer {
        logger.warn(GoogleEvent.GOOGLE_SIGN_IN_CANCELLED) {
            statusIn(cause.message)?.let { put(GoogleField.STATUS, it) }
        }
        return GoogleAnswer.Cancelled
    }

    private fun failed(cause: Exception): GoogleAnswer {
        logger.error(GoogleEvent.GOOGLE_SIGN_IN_FAILED, cause)
        return GoogleAnswer.Failed
    }
}

private val Credential.kind: CredentialKind
    get() = when (this) {
        is PasswordCredential -> CredentialKind.PASSWORD
        is PublicKeyCredential -> CredentialKind.PASSKEY
        is CustomCredential -> CredentialKind.CUSTOM
        else -> CredentialKind.OTHER
    }

/** Such as 16 in `[16] Account reauth failed`. */
internal fun statusIn(message: String?): Int? =
    Regex("""^\[?(\d+)[]:]""").find(message.orEmpty())?.groupValues?.get(1)?.toIntOrNull()

private fun newNonce(): String {
    val bytes = ByteArray(NONCE_BYTES).also(SecureRandom()::nextBytes)
    return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
}

private fun String.sha256(): String = MessageDigest.getInstance("SHA-256").digest(toByteArray())
    .joinToString("") { "%02x".format(it) }
