@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package io.github.ezio4518.questline.mac

import io.github.ezio4518.questline.core.logging.Logger
import io.github.ezio4518.questline.core.logging.warn
import io.github.ezio4518.questline.core.sync.Session
import io.github.ezio4518.questline.core.sync.SessionStore
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFDictionarySetValue
import platform.CoreFoundation.CFMutableDictionaryRef
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFStringRef
import platform.CoreFoundation.CFTypeRef
import platform.CoreFoundation.CFTypeRefVar
import platform.CoreFoundation.kCFBooleanTrue
import platform.CoreFoundation.kCFTypeDictionaryKeyCallBacks
import platform.CoreFoundation.kCFTypeDictionaryValueCallBacks
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSData
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.dataUsingEncoding
import platform.Security.SecItemAdd
import platform.Security.SecItemCopyMatching
import platform.Security.SecItemDelete
import platform.Security.SecItemUpdate
import platform.Security.errSecItemNotFound
import platform.Security.errSecSuccess
import platform.Security.kSecAttrAccount
import platform.Security.kSecAttrService
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecReturnData
import platform.Security.kSecValueData

private const val SERVICE = "io.github.ezio4518.questline"
private const val ACCOUNT = "session"

private enum class KeychainEvent { KEYCHAIN_REFUSED }

private enum class KeychainField { STATUS }

/** macOS lets only this app read it, and asks the user before another one does. */
internal class SessionInKeychain(
    private val logger: Logger,
    private val service: String = SERVICE
) : SessionStore {
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun read(): Session? = withContext(Dispatchers.IO) {
        try {
            find()?.let { json.decodeFromString<Session>(it) }
        } catch (_: SerializationException) {
            // The user can sign in again, but not repair this.
            null
        }
    }

    override suspend fun write(session: Session?) = withContext(Dispatchers.IO) {
        if (session == null) remove() else save(json.encodeToString(session))
    }

    private fun find(): String? = memScoped {
        val found = alloc<CFTypeRefVar>()
        val status = item({ set(kSecReturnData, kCFBooleanTrue) }) {
            SecItemCopyMatching(it, found.ptr)
        }
        if (status != errSecItemNotFound) check(status)
        if (status != errSecSuccess) return null
        (CFBridgingRelease(found.value) as? NSData)
            ?.let { NSString.create(it, NSUTF8StringEncoding)?.toString() }
    }

    private fun save(text: String) {
        val data =
            CFBridgingRetain(NSString.create(string = text).dataUsingEncoding(NSUTF8StringEncoding))
        try {
            val status = item { old ->
                dictionary({ set(kSecValueData, data) }) { new -> SecItemUpdate(old, new) }
            }
            if (status == errSecItemNotFound) {
                check(item({ set(kSecValueData, data) }) { SecItemAdd(it, null) })
            } else {
                check(status)
            }
        } finally {
            CFRelease(data)
        }
    }

    private fun remove() {
        val status = item { SecItemDelete(it) }
        if (status != errSecItemNotFound) check(status)
    }

    private fun check(status: Int) {
        if (status !=
            errSecSuccess
        ) {
            logger.warn(KeychainEvent.KEYCHAIN_REFUSED) { put(KeychainField.STATUS, status) }
        }
    }

    private fun <T> item(
        more: CFMutableDictionaryRef.() -> Unit = {},
        use: (CFMutableDictionaryRef) -> T
    ): T {
        val service = CFBridgingRetain(service)
        val account = CFBridgingRetain(ACCOUNT)
        return try {
            dictionary(
                {
                    set(kSecClass, kSecClassGenericPassword)
                    set(kSecAttrService, service)
                    set(kSecAttrAccount, account)
                    more()
                },
                use
            )
        } finally {
            CFRelease(service)
            CFRelease(account)
        }
    }
}

private fun <T> dictionary(
    fill: CFMutableDictionaryRef.() -> Unit,
    use: (CFMutableDictionaryRef) -> T
): T {
    val made = CFDictionaryCreateMutable(
        null,
        0,
        kCFTypeDictionaryKeyCallBacks.ptr,
        kCFTypeDictionaryValueCallBacks.ptr
    )!!
    return try {
        made.fill()
        use(made)
    } finally {
        CFRelease(made)
    }
}

private fun CFMutableDictionaryRef.set(key: CFStringRef?, value: CFTypeRef?) =
    CFDictionarySetValue(this, key, value)
