@file:OptIn(ExperimentalForeignApi::class)

package io.github.ezio4518.questline.mac

import io.github.ezio4518.questline.core.logging.Logger
import io.github.ezio4518.questline.core.logging.debug
import io.github.ezio4518.questline.core.logging.error
import io.github.ezio4518.questline.core.logging.warn
import io.github.ezio4518.questline.core.model.UpdateStep
import kotlin.concurrent.Volatile
import kotlin.math.max
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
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

private enum class UpdateEvent {
    UPDATE_FOUND,
    UPDATE_INSTALLING,
    UPDATE_REFUSED,
    UPDATE_NOT_INSTALLED,
    UPDATE_STUCK,
    UPDATE_BY_HAND
}

private enum class UpdateField { VERSION, PROBLEM }

private enum class UpdateProblem { DOWNLOAD, ZIP, SIGNATURE, VERSION }

/**
 * Brings each new release on this Mac. Only an app with the signature of this one takes its place.
 *
 * @param isBusy an install now would lose something, so it waits.
 * @param isSeen the window is open. An install ends the app, so there the user decides.
 */
internal class UpdatesOnMac(
    private val scope: CoroutineScope,
    private val logger: Logger,
    private val isBusy: () -> Boolean,
    private val isSeen: () -> Boolean
) {
    private val files = NSFileManager.defaultManager
    private val own = NSBundle.mainBundle.bundlePath
    private val installed = versionOf(own) ?: 0
    private val current = MutableStateFlow<UpdateStep?>(null)

    /** What the user can do for a new version. Null also when it comes by itself. */
    val step: StateFlow<UpdateStep?> = current

    /** It would be refused again. */
    @Volatile
    private var refused = 0

    /** A checked app that waits for its moment. */
    private var ready: String? = null

    fun start() {
        // One that was built from the code has no signature that a release could share.
        if (!hasReleaseSignature()) return
        val canReplace = files.isWritableFileAtPath(own.folder)
        if (!canReplace) logger.warn(UpdateEvent.UPDATE_BY_HAND)
        scope.launch {
            while (true) {
                val version = withContext(Dispatchers.IO) { newest() }
                // After a swap that got stuck, the folder has the only app that is left.
                if (version != null && canReplace && files.fileExistsAtPath(own)) {
                    ready = withContext(Dispatchers.IO) { fetch(version) }
                    installWhenFree()
                } else {
                    current.value = UpdateStep.BY_HAND.takeIf { version != null }
                }
                delay(EVERY)
            }
        }
    }

    /** The user tapped on what [step] says. */
    fun goOn() = when (step.value) {
        UpdateStep.BY_HAND -> openOnMac("$RELEASES/latest")
        UpdateStep.CONFIRM -> if (isBusy()) current.value = null else install(isUserHere = true)
        UpdateStep.ALLOW, null -> Unit
    }

    private suspend fun installWhenFree() {
        while (ready != null) {
            val isFree = !isBusy()
            current.value = UpdateStep.CONFIRM.takeIf { isFree && isSeen() }
            if (isFree && !isSeen()) install(isUserHere = false) else delay(LOOK_AGAIN)
        }
    }

    private fun install(isUserHere: Boolean) {
        val next = ready ?: return
        ready = null
        current.value = null
        logger.debug(UpdateEvent.UPDATE_INSTALLING) {
            put(UpdateField.VERSION, versionOf(next) ?: 0)
        }
        when (files.swap(own, next)) {
            Swap.DONE -> restart(isUserHere)
            Swap.UNDONE -> logger.warn(UpdateEvent.UPDATE_NOT_INSTALLED)
            Swap.STUCK -> {
                logger.error(UpdateEvent.UPDATE_STUCK)
                current.value = UpdateStep.BY_HAND
            }
        }
    }

    private fun newest(): Int? = NSURL(string = "$RELEASES/latest/download/version.txt").text()
        ?.trim()?.toIntOrNull()?.takeIf { it > max(installed, refused) }

    /** @return the path of a checked app, or null when the network failed or it isn't right. */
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

    private fun restart(isUserHere: Boolean) {
        val pid = NSProcessInfo.processInfo.processIdentifier
        val wait = "while kill -0 $pid 2>/dev/null; do sleep 0.2; done; "
        val notes = if (isUserHere) "" else " --args $AFTER_UPDATE"
        NSTask.launchedTaskWithLaunchPath("/bin/sh", listOf("-c", "${wait}open \"\$0\"$notes", own))
        NSApplication.sharedApplication.terminate(null)
    }
}

internal enum class Swap { DONE, UNDONE, STUCK }

/**
 * Puts [next] in the place of [own]. The folder of [next] goes away with the old app in it, unless
 * that is the only one left.
 */
internal fun NSFileManager.swap(own: String, next: String): Swap {
    val old = "${next.folder}/old.app"
    if (!moveItemAtPath(own, old, null)) return Swap.UNDONE
    val result = when {
        moveItemAtPath(next, own, null) -> Swap.DONE
        moveItemAtPath(old, own, null) -> Swap.UNDONE
        else -> Swap.STUCK
    }
    if (result != Swap.STUCK) removeItemAtPath(next.folder, null)
    return result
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
