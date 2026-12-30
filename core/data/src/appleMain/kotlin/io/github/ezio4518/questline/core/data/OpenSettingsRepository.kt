package io.github.ezio4518.questline.core.data

import io.github.ezio4518.questline.core.logging.Logger

/** Call it once for the whole app. A second open copy of the same file throws. */
fun openSettingsRepository(logger: Logger): SettingsRepository = storedSettings(
    shared = { "${appFolder()}/$SETTINGS_NAME" },
    device = { "${appFolder()}/$DEVICE_SETTINGS_NAME" },
    logger = logger
)
