package io.github.ezio4518.questline.core.data

import androidx.datastore.core.DataMigration
import androidx.datastore.core.DataStore
import androidx.datastore.core.IOException
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.ezio4518.questline.core.logging.Logger
import io.github.ezio4518.questline.core.logging.error
import io.github.ezio4518.questline.core.model.AppSettings
import io.github.ezio4518.questline.core.model.Intro
import io.github.ezio4518.questline.core.model.NoticeProblem
import io.github.ezio4518.questline.core.model.Settings
import io.github.ezio4518.questline.core.model.ThemeMode
import io.github.ezio4518.questline.core.model.WordingMode
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import okio.Path.Companion.toPath

internal const val SETTINGS_NAME = "settings.preferences_pb"
internal const val DEVICE_SETTINGS_NAME = "device.preferences_pb"

private val READ_AGAIN = 5.seconds

/** After a broken file, until [StoredSettingsRepository.restoreLost]. */
private val WERE_LOST = booleanPreferencesKey("were_lost")

/** Nobody can tell any more whether the user said no to it. */
private fun withoutAnswers(): MutablePreferences = mutablePreferencesOf(Keys.shareUsage to false)

/**
 * [SettingsRepository] in two small files.
 *
 * @param device holds what is only true on this device, so it stays out of a backup by the system.
 */
internal class StoredSettingsRepository(
    private val shared: DataStore<Preferences>,
    private val device: DataStore<Preferences>,
    private val logger: Logger
) : SettingsRepository {
    private val oneAtATime = Mutex()

    override val settings: Flow<AppSettings> =
        combine(shared.readable(withoutAnswers()), device.readable(emptyPreferences())) { a, b ->
            (a and b).toModel()
        }.distinctUntilChanged()

    override suspend fun read(): AppSettings = stored().toModel()

    override suspend fun update(change: (AppSettings) -> AppSettings): Boolean = try {
        oneAtATime.withLock { save(change) }
        true
    } catch (e: IOException) {
        logger.error(Event.SETTINGS_NOT_SAVED, e)
        false
    }

    override suspend fun restoreLost(change: (AppSettings) -> AppSettings) {
        if (stored()[WERE_LOST] == true && update(change)) shared.edit { it.remove(WERE_LOST) }
    }

    private suspend fun stored(): Preferences = shared.data.first() and device.data.first()

    /** Only what is different. A default that nobody touched can then still change in an update. */
    private suspend fun save(change: (AppSettings) -> AppSettings) {
        val old = stored().toModel()
        val before = old.toPreferences()
        val after = change(old).toPreferences()
        val changed = (before.keys + after.keys).filter { before[it] != after[it] }
        val (ofDevice, ofUser) = changed.partition { it in ON_THIS_DEVICE }
        for ((store, keys) in listOf(shared to ofUser, device to ofDevice)) {
            if (keys.isNotEmpty()) store.edit { file -> keys.forEach { file.put(it, after[it]) } }
        }
    }

    /** Never ends, so a screen follows again as soon as the file can be read. */
    private fun DataStore<Preferences>.readable(fallback: Preferences): Flow<Preferences> =
        data.retryWhen { e, attempt ->
            if (e !is IOException) return@retryWhen false
            if (attempt == 0L) logger.error(Event.SETTINGS_NOT_READ, e)
            emit(fallback)
            delay(READ_AGAIN)
            true
        }
}

/** The paths are asked for on the first read, because to find a folder can be slow. */
internal fun storedSettings(
    shared: () -> String,
    device: () -> String,
    logger: Logger,
    scope: CoroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
): SettingsRepository {
    fun open(
        path: () -> String,
        migrations: List<DataMigration<Preferences>>,
        fallback: () -> Preferences
    ) = PreferenceDataStoreFactory.createWithPath(
        corruptionHandler = ReplaceFileCorruptionHandler { e ->
            logger.error(Event.SETTINGS_LOST, e)
            fallback()
        },
        migrations = migrations,
        scope = scope
    ) { path().toPath() }

    val user = open(shared, emptyList()) { withoutAnswers().apply { this[WERE_LOST] = true } }
    val own = open(device, listOf(FromOneFile(user)), ::emptyPreferences)
    return StoredSettingsRepository(user, own, logger)
}

/** Older versions kept everything in one file. */
private class FromOneFile(private val old: DataStore<Preferences>) : DataMigration<Preferences> {
    override suspend fun shouldMigrate(currentData: Preferences): Boolean =
        ON_THIS_DEVICE.any { it in old.data.first() }

    override suspend fun migrate(currentData: Preferences): Preferences {
        val moved = old.data.first().asMap().filterKeys { it in ON_THIS_DEVICE }
        return currentData.toMutablePreferences().apply {
            (moved - currentData.asMap().keys).forEach { (key, value) -> put(key, value) }
        }
    }

    override suspend fun cleanUp() {
        old.edit { file -> ON_THIS_DEVICE.forEach { file.remove(it) } }
    }
}

private infix fun Preferences.and(device: Preferences): Preferences =
    toMutablePreferences().apply { device.asMap().forEach { (key, value) -> put(key, value) } }

@Suppress("UNCHECKED_CAST")
private fun MutablePreferences.put(key: Preferences.Key<*>, value: Any?) {
    if (value == null) remove(key) else this[key as Preferences.Key<Any>] = value
}

private fun AppSettings.toPreferences(): Map<Preferences.Key<*>, Any> =
    mutablePreferencesOf().also { it.save(this) }.asMap()

private val ON_THIS_DEVICE: Set<Preferences.Key<*>> =
    setOf(
        Keys.intro,
        Keys.openingCountedOn,
        Keys.titleModelRefusedOn,
        Keys.closedNoticeProblem,
        CalendarKeys.asked
    )

private object Keys {
    val dayBoundary = stringPreferencesKey("day_boundary")
    val wake = stringPreferencesKey("wake")
    val sleep = stringPreferencesKey("sleep")
    val mainQuestCap = intPreferencesKey("main_quest_cap")
    val escalation = booleanPreferencesKey("escalation")
    val autoRollover = booleanPreferencesKey("auto_rollover")
    val theme = stringPreferencesKey("theme")
    val wallpaperColors = booleanPreferencesKey("wallpaper_colors")
    val wording = stringPreferencesKey("wording")
    val shareUsage = booleanPreferencesKey("share_usage")
    val intro = stringPreferencesKey("intro")
    val openingCountedOn = stringPreferencesKey("opening_counted_on")
    val titleModelRefusedOn = stringPreferencesKey("title_model_refused_on")
    val closedNoticeProblem = stringPreferencesKey("closed_notice_problem")
}

/** A value that this version doesn't know, for example from a newer one, becomes the default. */
private fun Preferences.toModel(): AppSettings {
    val default = AppSettings()
    return AppSettings(
        rules = Settings(
            dayBoundary = (time(Keys.dayBoundary) ?: default.rules.dayBoundary)
                .coerceAtMost(Settings.LATEST_DAY_BOUNDARY),
            wake = time(Keys.wake) ?: default.rules.wake,
            sleep = time(Keys.sleep) ?: default.rules.sleep,
            mainQuestCap = (this[Keys.mainQuestCap] ?: default.rules.mainQuestCap)
                .coerceIn(Settings.MIN_MAIN_QUEST_CAP, Settings.MAX_MAIN_QUEST_CAP),
            escalation = this[Keys.escalation] ?: default.rules.escalation,
            autoRollover = this[Keys.autoRollover] ?: default.rules.autoRollover
        ),
        theme = ThemeMode.entries.find { it.name == this[Keys.theme] } ?: default.theme,
        wallpaperColors = this[Keys.wallpaperColors] ?: default.wallpaperColors,
        wording = WordingMode.entries.find { it.name == this[Keys.wording] } ?: default.wording,
        shareUsage = this[Keys.shareUsage] ?: default.shareUsage,
        panel = toPanelSettings(),
        notch = toNotchSettings(),
        calendar = toCalendarSettings(),
        mutedNotices = toMutedNotices(),
        intro = Intro.entries.find { it.name == this[Keys.intro] } ?: default.intro,
        openingCountedOn = date(Keys.openingCountedOn),
        titleModelRefusedOn = date(Keys.titleModelRefusedOn),
        closedNoticeProblem =
            NoticeProblem.entries.find { it.name == this[Keys.closedNoticeProblem] }
    )
}

private fun Preferences.time(key: Preferences.Key<String>): LocalTime? =
    this[key]?.let(LocalTime.Formats.ISO::parseOrNull)

private fun Preferences.date(key: Preferences.Key<String>): LocalDate? =
    this[key]?.let(LocalDate.Formats.ISO::parseOrNull)

private fun MutablePreferences.save(settings: AppSettings) {
    this[Keys.dayBoundary] = settings.rules.dayBoundary.toString()
    this[Keys.wake] = settings.rules.wake.toString()
    this[Keys.sleep] = settings.rules.sleep.toString()
    this[Keys.mainQuestCap] = settings.rules.mainQuestCap
    this[Keys.escalation] = settings.rules.escalation
    this[Keys.autoRollover] = settings.rules.autoRollover
    this[Keys.theme] = settings.theme.name
    this[Keys.wallpaperColors] = settings.wallpaperColors
    this[Keys.wording] = settings.wording.name
    this[Keys.shareUsage] = settings.shareUsage
    this[Keys.intro] = settings.intro.name
    settings.openingCountedOn?.let { this[Keys.openingCountedOn] = it.toString() }
    settings.titleModelRefusedOn?.let { this[Keys.titleModelRefusedOn] = it.toString() }
    settings.closedNoticeProblem?.let { this[Keys.closedNoticeProblem] = it.name }
    saveMuted(settings.mutedNotices)
    savePanel(settings.panel)
    saveNotch(settings.notch)
    saveCalendar(settings.calendar)
}
