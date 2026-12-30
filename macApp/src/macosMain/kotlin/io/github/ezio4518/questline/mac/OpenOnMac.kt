package io.github.ezio4518.questline.mac

import platform.AppKit.NSWorkspace
import platform.Foundation.NSCharacterSet
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.create
import platform.Foundation.stringByAddingPercentEncodingWithAllowedCharacters

/** Opens the app that [address] belongs to, from any thread. */
internal fun openOnMac(address: String) = NSOperationQueue.mainQueue.addOperationWithBlock {
    // Before macOS 14, only an address that is encoded already becomes a URL.
    val url = NSURL.URLWithString(address) ?: address.encoded()?.let(NSURL::URLWithString)
    url?.let { NSWorkspace.sharedWorkspace.openURL(it) }
}

private const val LETTERS = "abcdefghijklmnopqrstuvwxyz"

/** Without the brackets, which an address may have only around the number of a computer. */
private val ALLOWED = LETTERS + LETTERS.uppercase() + "0123456789-._~:/?#@!$&'()*+,;=%"
private val PERCENT_ALONE = Regex("%(?![0-9A-Fa-f]{2})")

/** With every character as a percent code that an address may not have. */
internal fun String.encoded(): String? {
    val allowed = NSCharacterSet.characterSetWithCharactersInString(ALLOWED)
    return NSString.create(string = replace(PERCENT_ALONE, "%25"))
        .stringByAddingPercentEncodingWithAllowedCharacters(allowed)
}
