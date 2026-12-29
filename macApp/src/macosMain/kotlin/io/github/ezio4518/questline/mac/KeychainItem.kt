@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package io.github.ezio4518.questline.mac

import io.github.ezio4518.questline.core.logging.Logger
import io.github.ezio4518.questline.core.logging.warn
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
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

private enum class KeychainEvent { KEYCHAIN_REFUSED }

private enum class KeychainField { STATUS }

/** The user said no, or the keychain is locked. */
internal class KeychainRefusedException : Exception()

/**
 * One text in the keychain. macOS lets only this app read it, and asks the user before another one
 * does.
 */
internal class KeychainItem(private val logger: Logger, private val account: String) {
    /**
     * @return null when there is none.
     * @throws KeychainRefusedException when macOS doesn't say.
     */
    fun find(): String? = memScoped {
        val found = alloc<CFTypeRefVar>()
        val status = item({ set(kSecReturnData, kCFBooleanTrue) }) {
            SecItemCopyMatching(it, found.ptr)
        }
        if (status == errSecItemNotFound) return null
        if (!check(status)) throw KeychainRefusedException()
        (CFBridgingRelease(found.value) as? NSData)
            ?.let { NSString.create(it, NSUTF8StringEncoding)?.toString() }
    }

    /** @return whether it was saved. */
    fun save(text: String): Boolean {
        val data =
            CFBridgingRetain(NSString.create(string = text).dataUsingEncoding(NSUTF8StringEncoding))
        return try {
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

    /** @return whether it is gone. */
    fun remove(): Boolean {
        val status = item { SecItemDelete(it) }
        return status == errSecItemNotFound || check(status)
    }

    private fun check(status: Int): Boolean {
        val isFine = status == errSecSuccess
        if (!isFine) {
            logger.warn(KeychainEvent.KEYCHAIN_REFUSED) { put(KeychainField.STATUS, status) }
        }
        return isFine
    }

    private fun <T> item(
        more: CFMutableDictionaryRef.() -> Unit = {},
        use: (CFMutableDictionaryRef) -> T
    ): T {
        val service = CFBridgingRetain(SERVICE)
        val account = CFBridgingRetain(account)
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
