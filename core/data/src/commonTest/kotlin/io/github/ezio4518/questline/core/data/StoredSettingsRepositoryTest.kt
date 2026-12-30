package io.github.ezio4518.questline.core.data

import androidx.datastore.core.DataStore
import androidx.datastore.core.IOException
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import io.github.ezio4518.questline.core.model.AppSettings
import io.github.ezio4518.questline.core.model.AskedEvents
import io.github.ezio4518.questline.core.model.CalendarId
import io.github.ezio4518.questline.core.model.CalendarSettings
import io.github.ezio4518.questline.core.model.EventDay
import io.github.ezio4518.questline.core.model.EventId
import io.github.ezio4518.questline.core.model.HandleColor
import io.github.ezio4518.questline.core.model.HandleSettings
import io.github.ezio4518.questline.core.model.Intro
import io.github.ezio4518.questline.core.model.NotchSettings
import io.github.ezio4518.questline.core.model.NoticeKind
import io.github.ezio4518.questline.core.model.NoticeProblem
import io.github.ezio4518.questline.core.model.PanelSettings
import io.github.ezio4518.questline.core.model.PanelSide
import io.github.ezio4518.questline.core.model.Settings
import io.github.ezio4518.questline.core.model.ThemeMode
import io.github.ezio4518.questline.core.model.WordingMode
import io.github.ezio4518.questline.core.testing.RecordingLogger
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlin.uuid.Uuid
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import okio.FileSystem
import okio.Path
import okio.SYSTEM

private val CHANGED = AppSettings(
    rules = Settings(
        dayBoundary = LocalTime(5, 30),
        wake = LocalTime(6, 0),
        sleep = LocalTime(0, 15),
        mainQuestCap = 7,
        escalation = false,
        autoRollover = false
    ),
    theme = ThemeMode.SYSTEM,
    wallpaperColors = false,
    wording = WordingMode.CLASSIC,
    shareUsage = true,
    recordScreens = true,
    intro = Intro.OPEN,
    openingCountedOn = LocalDate(2026, 12, 24),
    titleModelRefusedOn = LocalDate(2026, 12, 25),
    closedNoticeProblem = NoticeProblem.BLOCKED,
    notch = NotchSettings(showsDay = false, opensInFullScreen = true),
    panel = PanelSettings(
        isOn = true,
        handle = HandleSettings(PanelSide.LEFT, 60, 80, 30, 6, 90, HandleColor.GREY),
        hideWithKeyboard = false,
        hideInFullScreen = false,
        isOffered = false
    ),
    calendar = CalendarSettings(
        isOn = true,
        chosen = setOf(CalendarId("me/family")),
        isOffered = false,
        asked = AskedEvents(
            events = setOf(EventId("7")),
            days = setOf(EventDay(EventId("A 1/RID=2"), Instant.parse("2026-12-28T09:00:00Z")))
        )
    ),
    mutedNotices = setOf(NoticeKind.LOCK_IN, NoticeKind.WRAP_UP)
)

class StoredSettingsRepositoryTest {
    private val folder = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "settings-${Uuid.random()}"
    private val shared = folder / SETTINGS_NAME
    private val device = folder / DEVICE_SETTINGS_NAME
    private val logger = RecordingLogger()

    @BeforeTest
    fun makeTheFolder() = FileSystem.SYSTEM.createDirectory(folder)

    @AfterTest
    fun deleteTheFolder() = FileSystem.SYSTEM.deleteRecursively(folder)

    /** One start of the app. DataStore allows only one open copy of a file at a time. */
    private suspend fun start(use: suspend (SettingsRepository) -> Unit) = inScope { scope ->
        use(storedSettings({ "$shared" }, { "$device" }, logger, scope))
    }

    private suspend fun inScope(use: suspend (CoroutineScope) -> Unit) {
        val job = Job()
        use(CoroutineScope(Dispatchers.Default + job))
        job.cancelAndJoin()
    }

    /** Looks at a file or changes it while the app is not running. */
    private suspend fun edit(file: Path, change: (MutablePreferences) -> Unit = {}): Preferences {
        var result = emptyPreferences()
        inScope { scope ->
            val store = PreferenceDataStoreFactory.createWithPath(scope = scope) { file }
            result = store.edit(change)
        }
        return result
    }

    @Test
    fun aNewAppHasTheDefaults() = runTest {
        start { assertEquals(AppSettings(), it.settings.first()) }
    }

    @Test
    fun everySettingIsStillThereAfterARestart() = runTest {
        start { assertTrue(it.update { CHANGED }) }

        start { assertEquals(CHANGED, it.settings.first()) }
    }

    @Test
    fun quickChangesDoNotUndoEachOther() = runTest {
        start { repository ->
            coroutineScope {
                launch { repository.update { it.copy(theme = ThemeMode.LIGHT) } }
                launch { repository.update { it.copy(wording = WordingMode.CLASSIC) } }
            }

            assertEquals(
                AppSettings(theme = ThemeMode.LIGHT, wording = WordingMode.CLASSIC),
                repository.settings.first()
            )
        }
    }

    @Test
    fun theUsageIsOnlySharedAfterAYes() = runTest {
        edit(shared) { it[stringPreferencesKey("theme")] = "LIGHT" }
        start { assertFalse(it.read().shareUsage) }

        edit(shared) { it[booleanPreferencesKey("share_usage")] = true }
        start {
            assertTrue(it.read().shareUsage)
            assertFalse(it.read().mayRecord, "The recordings have a switch of their own")
        }
    }

    @Test
    fun unknownValuesBecomeTheDefaults() = runTest {
        edit(shared) {
            it[stringPreferencesKey("day_boundary")] = "4 o'clock"
            it[intPreferencesKey("main_quest_cap")] = 99
            it[stringPreferencesKey("theme")] = "SEPIA"
            it[intPreferencesKey("handle_position")] = 0
            it[stringPreferencesKey("handle_side")] = "TOP"
            it[stringSetPreferencesKey("muted_notices")] = setOf("LOCK_IN", "WEATHER")
            it[stringSetPreferencesKey("calendar_asked_days")] = setOf("7", "7 ", "monday 7")
        }

        val expected = AppSettings(
            rules = Settings(mainQuestCap = Settings.MAX_MAIN_QUEST_CAP),
            panel = PanelSettings(handle = HandleSettings(position = 15)),
            // Off, because the file is from before there was such a kind.
            mutedNotices = setOf(NoticeKind.LOCK_IN, NoticeKind.EVENT_SOON)
        )
        start { assertEquals(expected, it.settings.first()) }
    }

    @Test
    fun aDayThatStartedInTheEveningStartsAtNoonAtTheLatest() = runTest {
        edit(shared) { it[stringPreferencesKey("day_boundary")] = "23:00" }

        start { assertEquals(LocalTime(12, 0), it.read().rules.dayBoundary) }
    }

    @Test
    fun onlyWhatChangedIsWritten() = runTest {
        edit(shared) { it[stringPreferencesKey("wording")] = "POETIC" }

        start { repository -> repository.update { it.copy(theme = ThemeMode.LIGHT) } }

        val stored = edit(shared).asMap().mapKeys { it.key.name }
        assertEquals(mapOf<String, Any>("wording" to "POETIC", "theme" to "LIGHT"), stored)
    }

    @Test
    fun whatIsOnlyTrueOnThisDeviceIsInItsOwnFile() = runTest {
        start { it.update { CHANGED } }

        val keys = edit(device).asMap().keys.map { it.name }.toSet()
        assertEquals(
            setOf(
                "intro",
                "opening_counted_on",
                "title_model_refused_on",
                "closed_notice_problem",
                "calendar_asked_events",
                "calendar_asked_days"
            ),
            keys
        )
        assertEquals(emptySet(), edit(shared).asMap().keys.map { it.name }.intersect(keys))
    }

    @Test
    fun anUpdateTakesTheOldFileApartAndLosesNothing() = runTest {
        edit(shared) {
            it[stringPreferencesKey("theme")] = "LIGHT"
            it[stringPreferencesKey("intro")] = "DONE"
            it[stringSetPreferencesKey("calendar_asked_events")] = setOf("7")
        }

        repeat(2) {
            start { repository ->
                val settings = repository.settings.first()
                assertEquals(ThemeMode.LIGHT, settings.theme)
                assertEquals(Intro.DONE, settings.intro)
                assertEquals(AskedEvents(setOf(EventId("7"))), settings.calendar.asked)
            }
        }
        assertEquals(setOf("theme"), edit(shared).asMap().keys.map { it.name }.toSet())
    }

    @Test
    fun aBrokenFileStartsAgainWithoutSharingTheUsage() = runTest {
        start { it.update { CHANGED } }
        FileSystem.SYSTEM.write(shared) { writeUtf8("junk") }

        start { assertFalse(it.settings.first().shareUsage) }

        assertEquals(listOf("SETTINGS_LOST"), logger.entries.map { it.event })
    }

    @Test
    fun onlySettingsThatWereLostAreRestoredAndOnlyOnce() = runTest {
        start { it.restoreLost { CHANGED } }
        FileSystem.SYSTEM.write(shared) { writeUtf8("junk") }

        start { repository ->
            repository.restoreLost { it.copy(theme = ThemeMode.LIGHT) }
            repository.restoreLost { CHANGED }
            assertEquals(AppSettings(theme = ThemeMode.LIGHT), repository.read())
        }
    }

    @Test
    fun aFileThatCanNotBeReadIsReportedAndTriedAgain() = runTest {
        val broken = object : DataStore<Preferences> {
            var isBroken = true
            override val data: Flow<Preferences> = flow {
                if (isBroken) throw IOException("no")
                emit(preferencesOf(stringPreferencesKey("theme") to "LIGHT"))
            }

            override suspend fun updateData(
                transform: suspend (t: Preferences) -> Preferences
            ): Preferences = throw IOException("no")
        }
        val fine = object : DataStore<Preferences> {
            override val data: Flow<Preferences> = flowOf(emptyPreferences())

            override suspend fun updateData(
                transform: suspend (t: Preferences) -> Preferences
            ): Preferences = emptyPreferences()
        }
        val repository = StoredSettingsRepository(broken, fine, logger)

        assertEquals(AppSettings(), repository.settings.first())
        assertFailsWith<IOException> { repository.read() }
        assertFalse(repository.update { CHANGED })
        assertEquals(
            listOf("SETTINGS_NOT_READ", "SETTINGS_NOT_SAVED"),
            logger.entries.map { it.event }
        )

        val themes = repository.settings.map { it.theme }.onEach { broken.isBroken = false }
        assertEquals(listOf(ThemeMode.DARK, ThemeMode.LIGHT), themes.take(2).toList())
    }
}
