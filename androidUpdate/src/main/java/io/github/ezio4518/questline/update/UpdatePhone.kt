package io.github.ezio4518.questline.update

import android.app.ActivityManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.pm.PackageInfoCompat
import io.github.ezio4518.questline.core.analytics.Permission
import io.github.ezio4518.questline.core.analytics.PermissionAnswers
import io.github.ezio4518.questline.core.words.UpdateTexts
import java.io.File
import java.io.IOException

/** Port for what an update needs from Android. */
internal interface UpdatePhone {
    val now: Long

    val networkCost: NetworkCost

    /** Whether the user lets this app install something. */
    val isAllowed: Boolean

    val alwaysAsks: Boolean

    /** Whether an end of the app would disturb the user. */
    val isInUse: Boolean

    /** Whether [file] is this app in that [version]. Android checks the signature itself. */
    fun holds(file: File, version: Int): Boolean

    /**
     * Android's answer goes to [Updates.answered], unless it worked.
     *
     * @param isStillWanted asked when all is written, right before Android takes over.
     * @return false when it wasn't wanted any more.
     * @throws IOException when there is no room for a copy of the file.
     * @throws SecurityException when nobody may install anything on this phone.
     */
    fun install(
        file: File,
        version: Int,
        isUserHere: Boolean,
        isStillWanted: () -> Boolean
    ): Boolean

    fun openPermission()

    /** The user is back from a screen of the phone. */
    fun countAnswer()

    fun sayNoRoom()
}

internal class UpdatesOnAndroid(
    private val context: Context,
    private val answers: PermissionAnswers,
    private val isPanelInUse: () -> Boolean
) : UpdatePhone {
    private val installer = ApkInstaller(context)

    override val now: Long get() = System.currentTimeMillis()

    override val networkCost: NetworkCost
        get() {
            val connectivity = context.getSystemService(ConnectivityManager::class.java)
            val network = connectivity.getNetworkCapabilities(connectivity.activeNetwork)
            return when {
                network == null -> NetworkCost.PAID

                network.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) ->
                    NetworkCost.FREE

                Build.VERSION.SDK_INT < Build.VERSION_CODES.P ||
                    network.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_ROAMING) ->
                    NetworkCost.PAID

                else -> NetworkCost.ROAMING
            }
        }

    override val isAllowed: Boolean get() = context.packageManager.canRequestPackageInstalls()

    override val alwaysAsks: Boolean get() = Build.VERSION.SDK_INT < Build.VERSION_CODES.S

    override val isInUse: Boolean get() = isOnScreen() || isPanelInUse()

    /** The panel and the background work alone have another number. */
    private fun isOnScreen(): Boolean {
        val state = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(state)
        return state.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
    }

    override fun holds(file: File, version: Int): Boolean {
        val found = context.packageManager.getPackageArchiveInfo(file.path, 0) ?: return false
        return found.packageName == context.packageName &&
            PackageInfoCompat.getLongVersionCode(found) == version.toLong()
    }

    override fun install(
        file: File,
        version: Int,
        isUserHere: Boolean,
        isStillWanted: () -> Boolean
    ): Boolean = installer.install(file, version, isUserHere, isStillWanted)

    override fun openPermission() {
        answers.asked(Permission.INSTALL)
        val screen = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.fromParts("package", context.packageName, null)
        )
        try {
            context.startActivity(screen.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
            say(UpdateTexts.NO_SETTING)
        }
    }

    override fun countAnswer() = answers.found(Permission.INSTALL, isAllowed)

    override fun sayNoRoom() = say(UpdateTexts.NO_ROOM)

    private fun say(text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()
}
