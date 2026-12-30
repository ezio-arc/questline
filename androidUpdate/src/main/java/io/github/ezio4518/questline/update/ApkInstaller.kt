package io.github.ezio4518.questline.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import androidx.core.content.IntentCompat
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

private const val VERSION = "version"
private const val IS_USER_HERE = "is_user_here"

internal class ApkInstaller(private val context: Context) {
    /** When it works, Android ends this app and starts the new one for its broadcast. */
    fun install(
        file: File,
        version: Int,
        isUserHere: Boolean,
        isStillWanted: () -> Boolean
    ): Boolean {
        val installer = context.packageManager.packageInstaller
        // Each one that waited for an answer still holds a copy of its file.
        installer.mySessions.forEach { installer.abandonSession(it.sessionId) }
        val id = installer.createSession(parameters())
        var isHandedOver = false
        try {
            installer.openSession(id).use { session ->
                session.write(file)
                if (isStillWanted()) {
                    session.commit(answer(id, version, isUserHere).intentSender)
                    isHandedOver = true
                }
            }
        } finally {
            if (!isHandedOver) installer.abandonSession(id)
        }
        return isHandedOver
    }

    private fun PackageInstaller.Session.write(file: File) =
        openWrite("questline", 0, file.length()).use { to ->
            file.inputStream().use { it.copyTo(to) }
            fsync(to)
        }

    private fun parameters() =
        PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }

    private fun answer(id: Int, version: Int, isUserHere: Boolean): PendingIntent {
        val intent = Intent(context, InstallReceiver::class.java)
            .putExtra(VERSION, version)
            .putExtra(IS_USER_HERE, isUserHere)
        // Android writes the result into it.
        val mutable =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or mutable
        return PendingIntent.getBroadcast(context, id, intent, flags)
    }
}

/** Hears how an install went. After one that worked, the new app hears of it, and has nothing to do. */
class InstallReceiver :
    BroadcastReceiver(),
    KoinComponent {
    private val updates: Updates by inject()
    private val scope: CoroutineScope by inject()

    override fun onReceive(context: Context, intent: Intent) {
        val status =
            intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val isUserHere = intent.getBooleanExtra(IS_USER_HERE, false)
        when {
            status == PackageInstaller.STATUS_SUCCESS -> Unit

            status == PackageInstaller.STATUS_PENDING_USER_ACTION && isUserHere ->
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                    ?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }

            else -> tell(intent.getIntExtra(VERSION, 0), status, isUserHere)
        }
    }

    private fun tell(version: Int, status: Int, isUserHere: Boolean) {
        val pending = goAsync()
        scope.launch(Dispatchers.Main) {
            try {
                updates.answered(version, status, isUserHere)
            } finally {
                pending.finish()
            }
        }
    }
}
