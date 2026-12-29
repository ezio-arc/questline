package io.github.ezio4518.questline.update

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.edit
import io.github.ezio4518.questline.core.logging.Logger
import io.github.ezio4518.questline.core.logging.debug
import io.github.ezio4518.questline.core.logging.warn
import io.github.ezio4518.questline.core.model.UpdateStep
import java.io.File
import java.io.IOException
import kotlin.concurrent.Volatile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val PREFS = "updates"
private const val TRIED = "tried"

private enum class Event { UPDATE_FOUND, UPDATE_INSTALLING, UPDATE_REFUSED }

private enum class Field { VERSION, STATUS }

/**
 * Brings each new release on the phone. Android installs it only when it has the same signature as
 * this app, so a wrong file does nothing.
 *
 * @param installed the version code of this app.
 * @param isPanelOpen an install ends the app, so it waits until nobody looks at it.
 */
class Updates(
    private val context: Context,
    private val feed: ReleaseFeed,
    private val installed: Int,
    private val logger: Logger,
    private val isPanelOpen: () -> Boolean
) {
    private val installer = ApkInstaller(context)
    private val oneByOne = Mutex()
    private val current = MutableStateFlow<UpdateStep?>(null)

    /** Android said no to this file, and would again. */
    @Volatile
    private var isRefused = false

    /** Null also when a new version is ready that needs nobody. */
    val step: StateFlow<UpdateStep?> = current.asStateFlow()

    /**
     * The version that this app tried to install by itself. When it is still not on the phone, Play
     * Protect asked and got no yes, and a second try would open the same question out of nowhere.
     */
    private val prefs get() = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val folder get() = File(context.noBackupFilesDir, "updates")

    /** @return false when the network failed. */
    internal suspend fun download(): Boolean = onDisk {
        try {
            val newest = feed.newest()
            val target = apkOf(newest)
            folder.listFiles()?.filter { it != target }?.forEach { it.delete() }
            if (newest > installed && !target.exists()) {
                logger.debug(Event.UPDATE_FOUND) { put(Field.VERSION, newest) }
                folder.mkdirs()
                feed.download(newest, target)
                isRefused = false
            }
            true
        } catch (_: IOException) {
            false
        }
    }.also { look() }

    /** Also for every return to the app, because Android doesn't say when the user allowed it. */
    suspend fun look() {
        val (hasOne, hasTried) = onDisk {
            val version = ready()?.let(::versionOf)
            (version != null) to (version == prefs.getInt(TRIED, 0))
        }
        current.value = when {
            !hasOne -> null
            !context.packageManager.canRequestPackageInstalls() -> UpdateStep.ALLOW
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S -> UpdateStep.CONFIRM
            isRefused -> null
            hasTried -> UpdateStep.CONFIRM
            else -> null
        }
    }

    /** @return false when somebody uses the app right now. */
    internal suspend fun installQuietly(): Boolean {
        look()
        val file = onDisk { ready() }
        val isWanted = file != null && step.value == null && !isRefused
        val isInUse = isOnScreen() || isPanelOpen()
        if (isWanted && !isInUse) install(file, isUserHere = false)
        return !isWanted || !isInUse
    }

    /** The user tapped on what [step] says. */
    suspend fun goOn() {
        when (step.value) {
            UpdateStep.ALLOW -> context.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.fromParts("package", context.packageName, null)
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )

            UpdateStep.CONFIRM -> onDisk { ready() }?.let { install(it, isUserHere = true) }

            UpdateStep.BY_HAND, null -> Unit
        }
    }

    internal fun needsAnswer() {
        current.value = UpdateStep.CONFIRM
    }

    internal fun failed(status: Int) {
        isRefused = true
        current.value = null
        logger.warn(Event.UPDATE_REFUSED) { put(Field.STATUS, status) }
    }

    private suspend fun install(file: File, isUserHere: Boolean) = onDisk {
        val version = versionOf(file) ?: 0
        logger.debug(Event.UPDATE_INSTALLING) { put(Field.VERSION, version) }
        prefs.edit(commit = true) { putInt(TRIED, version) }
        installer.install(file, isUserHere)
    }

    private fun ready(): File? = folder.listFiles()
        ?.filter { (versionOf(it) ?: 0) > installed }
        ?.maxByOrNull { versionOf(it) ?: 0 }

    private fun apkOf(version: Int) = File(folder, "$version.apk")

    /** The panel and the background work alone have another number. */
    private fun isOnScreen(): Boolean {
        val state = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(state)
        return state.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
    }

    private suspend fun <T> onDisk(work: () -> T): T =
        withContext(Dispatchers.IO) { oneByOne.withLock { work() } }
}

/** Null for a download that isn't complete. */
internal fun versionOf(file: File): Int? =
    file.name.takeIf { it.endsWith(".apk") }?.removeSuffix(".apk")?.toIntOrNull()
