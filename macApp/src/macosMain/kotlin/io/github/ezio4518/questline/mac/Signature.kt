@file:OptIn(ExperimentalForeignApi::class)

package io.github.ezio4518.questline.mac

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.value
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFURLRef
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSBundle
import platform.Foundation.NSURL
import platform.Security.SecCodeCopyDesignatedRequirement
import platform.Security.SecRequirementCopyString
import platform.Security.SecRequirementRef
import platform.Security.SecRequirementRefVar
import platform.Security.SecStaticCodeCheckValidity
import platform.Security.SecStaticCodeCreateWithPath
import platform.Security.SecStaticCodeRef
import platform.Security.SecStaticCodeRefVar
import platform.Security.errSecSuccess
import platform.Security.kSecCSCheckAllArchitectures
import platform.Security.kSecCSStrictValidate

/** An app without a certificate is known by its own bytes only, so no other one is like it. */
internal fun hasReleaseSignature(): Boolean = withRuleOf(ownPath) { rule ->
    memScoped {
        val text = alloc<platform.CoreFoundation.CFStringRefVar>()
        SecRequirementCopyString(rule, 0u, text.ptr) == errSecSuccess &&
            (CFBridgingRelease(text.value) as? String)?.contains("certificate leaf") == true
    }
} ?: false

/** Whether nobody changed [app], and it has the same name and the same certificate as [own]. */
internal fun isSignedLikeThis(app: String, own: String = ownPath): Boolean =
    withRuleOf(own) { rule ->
        withCode(app) { code ->
            val flags = kSecCSCheckAllArchitectures or kSecCSStrictValidate
            SecStaticCodeCheckValidity(code, flags, rule) == errSecSuccess
        }
    } ?: false

private val ownPath get() = NSBundle.mainBundle.bundlePath

private fun <T> withRuleOf(app: String, use: (SecRequirementRef) -> T): T? = withCode(app) { code ->
    memScoped {
        val rule = alloc<SecRequirementRefVar>()
        SecCodeCopyDesignatedRequirement(code, 0u, rule.ptr)
        rule.value?.let { ref -> use(ref).also { CFRelease(ref) } }
    }
}

private fun <T> withCode(app: String, use: (SecStaticCodeRef) -> T): T? = memScoped {
    val url: CFURLRef = CFBridgingRetain(NSURL.fileURLWithPath(app))!!.reinterpret()
    val code = alloc<SecStaticCodeRefVar>()
    SecStaticCodeCreateWithPath(url, 0u, code.ptr)
    CFRelease(url)
    code.value?.let { ref -> use(ref).also { CFRelease(ref) } }
}
