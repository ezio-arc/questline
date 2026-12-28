package io.github.ezio4518.questline.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import androidx.core.content.IntentCompat
import java.io.File
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

private const val IS_USER_HERE = "is_user_here"

internal class ApkInstaller(private val context: Context) {
    /** When it works, Android ends this app and starts the new one for its broadcast. */
    fun install(file: File, isUserHere: Boolean) {
        val installer = context.packageManager.packageInstaller
        // Each one that waited for an answer still holds a copy of its file.
        installer.mySessions.forEach { installer.abandonSession(it.sessionId) }
        val id = installer.createSession(parameters())
        installer.openSession(id).use { session ->
            session.openWrite("questline", 0, file.length()).use { to ->
                file.inputStream().use { it.copyTo(to) }
                session.fsync(to)
            }
            session.commit(answer(id, isUserHere).intentSender)
        }
    }

    private fun parameters() =
        PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }

    private fun answer(id: Int, isUserHere: Boolean): PendingIntent {
        val intent = Intent(context, InstallReceiver::class.java).putExtra(IS_USER_HERE, isUserHere)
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

    override fun onReceive(context: Context, intent: Intent) {
        val failure = PackageInstaller.STATUS_FAILURE
        when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, failure)) {
            PackageInstaller.STATUS_SUCCESS -> Unit

            PackageInstaller.STATUS_PENDING_USER_ACTION ->
                if (intent.getBooleanExtra(IS_USER_HERE, false)) {
                    IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                        ?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                } else {
                    updates.needsAnswer()
                }

            // The user said no, or missed the question of Play Protect. From now on it is up to them.
            PackageInstaller.STATUS_FAILURE_ABORTED -> updates.needsAnswer()

            else -> updates.failed(status)
        }
    }
}
