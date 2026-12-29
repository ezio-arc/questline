package io.github.ezio4518.questline.mac

import io.github.ezio4518.questline.core.logging.Logger
import io.github.ezio4518.questline.core.logging.warn
import io.github.ezio4518.questline.core.sync.GoogleProof
import io.github.ezio4518.questline.core.sync.Supabase
import io.github.ezio4518.questline.feature.settings.GoogleAnswer
import io.github.ezio4518.questline.feature.settings.GoogleLogin
import kotlin.coroutines.resume
import kotlin.io.encoding.Base64
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.AppKit.NSWindow
import platform.AuthenticationServices.ASPresentationAnchor
import platform.AuthenticationServices.ASWebAuthenticationPresentationContextProvidingProtocol
import platform.AuthenticationServices.ASWebAuthenticationSession
import platform.AuthenticationServices.ASWebAuthenticationSessionErrorCodeCanceledLogin
import platform.CoreCrypto.CC_SHA256
import platform.CoreCrypto.CC_SHA256_DIGEST_LENGTH
import platform.Foundation.NSError
import platform.Foundation.NSURL
import platform.Foundation.NSURLComponents
import platform.Foundation.NSURLQueryItem
import platform.darwin.NSObject
import platform.posix.arc4random_buf

private const val SCHEME = "questline"

/** The login service sends the browser only to addresses on its list. */
private const val WAY_BACK = "$SCHEME://login"
private const val VERIFIER_BYTES = 32

private enum class GoogleEvent { GOOGLE_SIGN_IN_FAILED }

private enum class GoogleField { CODE, REASON }

/** Why the login service itself sent the browser back, under its own names in small letters. */
internal enum class LoginRefusal {
    ACCESS_DENIED,
    SIGNUP_DISABLED,
    USER_BANNED,
    EMAIL_EXISTS,
    PROVIDER_EMAIL_NEEDS_VERIFICATION,
    BAD_OAUTH_STATE,
    BAD_OAUTH_CALLBACK,
    UNEXPECTED_FAILURE,
    OTHER
}

/** Google's page in the user's own browser, where the user may be signed in already. */
internal class GoogleOnMac(
    private val supabase: Supabase,
    private val logger: Logger,
    private val window: () -> NSWindow
) : GoogleLogin {
    private val anchor = Anchor()

    override suspend fun ask(): GoogleAnswer {
        val verifier = randomBytes().toUrlText()
        // The browser gets only the hash, so a code that another app catches is no use alone.
        val page = supabase.googlePage(challengeOf(verifier), WAY_BACK)
        val (answer, error) = browse(page)
        val code = answer?.parameter("code")
        val refusal = answer?.refusal()
        return when {
            code != null -> GoogleAnswer.Proof(GoogleProof.Code(code, verifier))

            refusal == LoginRefusal.ACCESS_DENIED -> GoogleAnswer.Cancelled

            error?.code == ASWebAuthenticationSessionErrorCodeCanceledLogin ->
                GoogleAnswer.Cancelled

            else -> {
                logger.warn(GoogleEvent.GOOGLE_SIGN_IN_FAILED) {
                    error?.let { put(GoogleField.CODE, it.code) }
                    refusal?.let { put(GoogleField.REASON, it) }
                }
                GoogleAnswer.Failed
            }
        }
    }

    private suspend fun browse(page: String): Pair<NSURL?, NSError?> =
        suspendCancellableCoroutine { waiting ->
            val session = ASWebAuthenticationSession(
                uRL = NSURL(string = page),
                callbackURLScheme = SCHEME
            ) { answer, error ->
                if (waiting.isActive) waiting.resume(answer to error)
            }
            session.presentationContextProvider = anchor
            waiting.invokeOnCancellation { session.cancel() }
            val isStarted = session.start()
            if (!isStarted && waiting.isActive) waiting.resume(null to null)
        }

    private inner class Anchor :
        NSObject(),
        ASWebAuthenticationPresentationContextProvidingProtocol {
        override fun presentationAnchorForWebAuthenticationSession(
            session: ASWebAuthenticationSession
        ): ASPresentationAnchor = window()
    }
}

/** Null for an answer without an error. Only the user's own no comes without an `error_code`. */
internal fun NSURL.refusal(): LoginRefusal? {
    val error = parameter("error") ?: return null
    val name = parameter("error_code") ?: error
    return LoginRefusal.entries.find { it.name.lowercase() == name } ?: LoginRefusal.OTHER
}

/** What the browser may see of [verifier], by RFC 7636. */
internal fun challengeOf(verifier: String): String =
    verifier.encodeToByteArray().sha256().toUrlText()

private fun NSURL.parameter(name: String): String? = NSURLComponents(this, false).queryItems
    ?.filterIsInstance<NSURLQueryItem>()?.firstOrNull { it.name == name }?.value

@OptIn(ExperimentalForeignApi::class)
private fun randomBytes() = ByteArray(VERIFIER_BYTES).apply {
    usePinned { arc4random_buf(it.addressOf(0), size.convert()) }
}

@OptIn(ExperimentalForeignApi::class)
private fun ByteArray.sha256(): ByteArray {
    val hash = UByteArray(CC_SHA256_DIGEST_LENGTH)
    usePinned { from ->
        hash.usePinned { to -> CC_SHA256(from.addressOf(0), size.convert(), to.addressOf(0)) }
    }
    return hash.toByteArray()
}

private fun ByteArray.toUrlText() =
    Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT).encode(this)
