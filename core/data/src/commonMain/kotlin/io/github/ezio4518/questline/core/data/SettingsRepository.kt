package io.github.ezio4518.questline.core.data

import io.github.ezio4518.questline.core.model.AppSettings
import kotlinx.coroutines.flow.Flow

/** The one way to the stored settings. */
interface SettingsRepository {
    /** The defaults stand in while they can't be read, so that a screen has something to show. */
    val settings: Flow<AppSettings>

    /**
     * For whatever acts on them. It throws when they can't be read, because to act on the defaults
     * could change the user's tasks.
     */
    suspend fun read(): AppSettings

    /**
     * @param change gets the settings as they are stored now, so two quick changes can't undo each
     * other.
     * @return false when it couldn't be saved.
     */
    suspend fun update(change: (AppSettings) -> AppSettings): Boolean

    /** Does nothing, unless a broken file had to start again with the defaults. */
    suspend fun restoreLost(change: (AppSettings) -> AppSettings)
}
