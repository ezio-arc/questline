package io.github.ezio4518.questline.core.data

import android.content.Context
import io.github.ezio4518.questline.core.logging.Logger

/** Call it once for the whole app. A second open copy of the same file throws. */
fun openSettingsRepository(context: Context, logger: Logger): SettingsRepository {
    val app = context.applicationContext
    return storedSettings(
        shared = { app.filesDir.resolve(SETTINGS_NAME).path },
        device = { app.noBackupFilesDir.resolve(DEVICE_SETTINGS_NAME).path },
        logger = logger
    )
}
