@file:OptIn(ExperimentalForeignApi::class)

package io.github.ezio4518.questline.mac

import io.github.ezio4518.questline.core.logging.Logger
import io.github.ezio4518.questline.core.logging.debug
import io.github.ezio4518.questline.core.logging.warn
import kotlin.concurrent.Volatile
import kotlin.math.max
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import platform.AppKit.NSApplication
import platform.Foundation.NSBundle
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSString
import platform.Foundation.NSTask
import platform.Foundation.NSURL
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.dataWithContentsOfURL
import platform.Foundation.launchedTaskWithLaunchPath
import platform.Foundation.stringWithContentsOfURL
import platform.Foundation.waitUntilExit
import platform.Foundation.writeToFile

private const val RELEASES = "https://github.com/ezio4518/questline/releases"
private const val FOLDER = ".Questline-update"
private val EVERY = 6.hours
private val LOOK_AGAIN = 1.minutes

/** Tells the next start that nobody asked for the window. */
internal const val AFTER_UPDATE = "--after-update"

private enum class UpdateEvent { UPDATE_FOUND, UPDATE_INSTALLING, UPDATE_REFUSED }

private enum class UpdateField { VERSION, PROBLEM }

private enum class UpdateProblem { DOWNLOAD, ZIP, SIGNATURE, VERSION }

/**
 * Brings each new release on this Mac. Only an app with the signature of this one takes its place.
 *
 * @param isInUse an install ends the app, so it waits until nobody looks at it.
 */
internal class UpdatesOnMac(
    private val scope: CoroutineScope,
    private val logger: Logger,
    private val isInUse: () -> Boolean
) {
    private val files = NSFileManager.defaultManager
    private val own = NSBundle.mainBundle.bundlePath
    private val installed = versionOf(own) ?: 0

    /** It would be refused again. */
    @Volatile
    private var refused = 0

    fun start() {
        // One that was built from the code has no signature that a release could share.
        if (!hasReleaseSignature() || !files.isWritableFileAtPath(own.folder)) return
        scope.launch {
            while (true) {
                val next = withContext(Dispatchers.IO) { fetch() }
                if (next != null) {
                    while (isInUse()) delay(LOOK_AGAIN)
                    if (replaceWith(next)) return@launch restart()
                }
                delay(EVERY)
            }
        }
    }

    /** @return the path of a checked app, or null when there is none or the network failed. */
    private fun fetch(): String? = NSURL(string = "$RELEASES/latest/download/version.txt").text()
        ?.trim()?.toIntOrNull()?.takeIf { it > max(installed, refused) }?.let(::fetch)

    private fun fetch(version: Int): String? {
        logger.debug(UpdateEvent.UPDATE_FOUND) { put(UpdateField.VERSION, version) }
        // On the disk of the app, so that the last step is only a rename.
        val folder = "${own.folder}/$FOLDER"
        files.removeItemAtPath(folder, null)
        files.createDirectoryAtPath(folder, true, null, null)
        val app = "$folder/Questline.app"
        val problem = when {
            !download(version, "$folder/app.zip") -> UpdateProblem.DOWNLOAD
            !run("/usr/bin/ditto", "-x", "-k", "$folder/app.zip", folder) -> UpdateProblem.ZIP
            !isSignedLikeThis(app) -> UpdateProblem.SIGNATURE
            versionOf(app) != version -> UpdateProblem.VERSION
            else -> null
        }
        if (problem == null) return app
        if (problem != UpdateProblem.DOWNLOAD) refused = version
        logger.warn(UpdateEvent.UPDATE_REFUSED) { put(UpdateField.PROBLEM, problem) }
        files.removeItemAtPath(folder, null)
        return null
    }

    private fun download(version: Int, target: String): Boolean =
        NSData.dataWithContentsOfURL(NSURL(string = "$RELEASES/download/v$version/Questline.zip"))
            ?.writeToFile(target, atomically = true) ?: false

    private fun replaceWith(next: String): Boolean {
        val old = "${next.folder}/old.app"
        logger.debug(UpdateEvent.UPDATE_INSTALLING) {
            put(UpdateField.VERSION, versionOf(next) ?: 0)
        }
        if (!files.moveItemAtPath(own, old, null)) return false
        val isIn = files.moveItemAtPath(next, own, null)
        if (!isIn) files.moveItemAtPath(old, own, null)
        files.removeItemAtPath(next.folder, null)
        return isIn
    }

    private fun restart() {
        val pid = NSProcessInfo.processInfo.processIdentifier
        val wait = "while kill -0 $pid 2>/dev/null; do sleep 0.2; done; "
        NSTask.launchedTaskWithLaunchPath(
            "/bin/sh",
            listOf("-c", wait + "open \"\$0\" --args $AFTER_UPDATE", own)
        )
        NSApplication.sharedApplication.terminate(null)
    }
}

private fun run(vararg command: String): Boolean {
    val task = NSTask.launchedTaskWithLaunchPath(command.first(), command.drop(1))
    task.waitUntilExit()
    return task.terminationStatus == 0
}

private fun NSURL.text() = NSString.stringWithContentsOfURL(this, NSUTF8StringEncoding, null)

private fun versionOf(app: String): Int? =
    (NSBundle.bundleWithPath(app)?.objectForInfoDictionaryKey("CFBundleVersion") as? String)
        ?.toIntOrNull()

private val String.folder get() = substringBeforeLast('/')
