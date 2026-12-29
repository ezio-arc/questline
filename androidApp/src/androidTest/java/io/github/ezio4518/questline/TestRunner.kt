package io.github.ezio4518.questline

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import androidx.test.runner.AndroidJUnitRunner
import java.io.File

private const val OF_THE_TESTS = "tests"

/**
 * Starts the app on files of its own. The tests delete every task, and on a phone where somebody
 * uses the debug app, the login would even carry that to the other devices.
 */
class TestRunner : AndroidJUnitRunner() {
    override fun newApplication(
        loader: ClassLoader,
        className: String,
        context: Context
    ): Application = super.newApplication(loader, AppOnOwnFiles::class.java.name, context)
}

/** Not a wrapper around the context of the app, because Android casts that one for each receiver. */
class AppOnOwnFiles : QuestlineApp() {
    /** A finished day of the last run would make the user of the first pages a known one. */
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        for (name in databaseList()) {
            if (name.startsWith("$OF_THE_TESTS-")) super.deleteDatabase(name)
        }
    }

    /** WorkManager passes a whole path, which already comes from the folder of the tests. */
    private fun ownName(name: String) = if (File(name).isAbsolute) name else "$OF_THE_TESTS-$name"

    private fun ownFolder(parent: File) = File(parent, OF_THE_TESTS).apply { mkdirs() }

    override fun getFilesDir(): File = ownFolder(super.getFilesDir())

    override fun getNoBackupFilesDir(): File = ownFolder(super.getNoBackupFilesDir())

    override fun getDatabasePath(name: String): File = super.getDatabasePath(ownName(name))

    override fun deleteDatabase(name: String): Boolean = super.deleteDatabase(ownName(name))

    override fun getSharedPreferences(name: String, mode: Int): SharedPreferences =
        super.getSharedPreferences(ownName(name), mode)
}
