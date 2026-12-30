package io.github.ezio4518.questline.feature.settings

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.github.ezio4518.questline.core.data.BackupState
import io.github.ezio4518.questline.core.data.CalendarState
import io.github.ezio4518.questline.core.model.AppSettings
import io.github.ezio4518.questline.core.model.CalendarId
import io.github.ezio4518.questline.core.model.CalendarInfo
import io.github.ezio4518.questline.core.model.CalendarProblem
import io.github.ezio4518.questline.core.model.CalendarSettings
import io.github.ezio4518.questline.core.model.CalendarSnapshot
import io.github.ezio4518.questline.core.model.NoticeHealth
import io.github.ezio4518.questline.core.model.PanelHealth
import io.github.ezio4518.questline.core.model.PanelSettings
import io.github.ezio4518.questline.core.model.PhoneBrand
import io.github.ezio4518.questline.core.model.ThemeMode
import io.github.ezio4518.questline.core.model.WordingMode
import io.github.ezio4518.questline.core.sync.SyncProblem
import io.github.ezio4518.questline.core.sync.User
import io.github.ezio4518.questline.core.words.words
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import org.junit.Rule
import org.junit.Test

class SettingsScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = TALL)

    private fun shoot(
        settings: AppSettings = AppSettings(),
        notSaved: Boolean = false,
        health: PanelHealth = PanelHealth(isAllowed = false),
        notices: NoticeHealth = NoticeHealth(),
        calendar: CalendarState = CalendarState(CalendarSnapshot.Off),
        account: AccountState = AccountState(),
        about: AboutApp = ON_ANDROID,
        updatesAreOff: Boolean = false,
        hasNotch: Boolean = false
    ) = paparazzi.snapshot {
        QuestlineTheme(
            dark = settings.theme != ThemeMode.LIGHT,
            words = settings.wording.words
        ) {
            val state = SettingsState(
                settings = settings,
                about = about,
                notSaved = notSaved,
                panelHealth = health,
                noticeHealth = notices,
                calendar = calendar,
                hasNotch = hasNotch
            )
            SettingsScreen(
                state = state,
                onChange = {},
                panelActions = PanelActions(),
                onNoticesOpen = {},
                onAlarmsOpen = {},
                onCalendarConnect = {},
                onCalendarFix = {},
                account = account,
                onUpdatesAllow = {}.takeIf { updatesAreOff }
            )
        }
    }

    @Test
    fun defaults() = shoot()

    @Test
    fun lightClassic() = shoot(
        AppSettings(
            theme = ThemeMode.LIGHT,
            wording = WordingMode.CLASSIC,
            panel = PanelSettings(isOn = true)
        ),
        notSaved = true,
        notices = NoticeHealth(isAllowed = false, isExact = false)
    )

    /** Without the groups in between, because the last one is below the end of the picture. */
    @Test
    fun updatesAreOff() = shoot(about = ON_ANDROID.copy(groups = emptySet()), updatesAreOff = true)

    @Test
    fun nothingIsSharedAtFirst() = shoot(about = WITH_USAGE)

    @Test
    fun usageAndRecordingsAreShared() = shoot(
        AppSettings(theme = ThemeMode.LIGHT, shareUsage = true, recordScreens = true),
        about = WITH_USAGE
    )

    @Test
    fun withTheHandle() {
        paparazzi.unsafeUpdateConfig(TALL.copy(screenHeight = 6700))
        shoot(
            AppSettings(panel = PanelSettings(isOn = true)),
            health = PanelHealth(isSpared = false, wasStopped = true, brand = PhoneBrand.XIAOMI)
        )
    }

    @Test
    fun withCalendars() {
        val own = CalendarInfo(CalendarId("a"), "me@example.com", "me@example.com", isMain = true)
        val family = CalendarInfo(CalendarId("b"), "Family", "me@example.com", isMain = false)
        val events = CalendarSnapshot.Connected(emptyList())
        shoot(
            AppSettings(calendar = CalendarSettings(isOn = true)),
            calendar = CalendarState(events, listOf(own, family), setOf(own.id))
        )
    }

    @Test
    fun withoutACalendar() = shoot(
        AppSettings(calendar = CalendarSettings(isOn = true)),
        calendar = CalendarState(CalendarSnapshot.Broken(CalendarProblem.NO_CALENDAR))
    )

    @Test
    fun backupIsBehind() {
        paparazzi.unsafeUpdateConfig(DeviceConfig.PIXEL_6A)
        val backup =
            BackupState(User("me", "me@example.com"), problem = SyncProblem.OFFLINE)
        shoot(account = AccountState(backup, problem = AccountProblem.NOT_REMOVED))
    }

    @Test
    fun onAMac() {
        paparazzi.unsafeUpdateConfig(TALL.copy(screenHeight = 6200))
        shoot(about = ON_A_MAC, hasNotch = true)
    }

    /** Without the groups in between, so that the one of the Mac is in the picture. */
    @Test
    fun onAMacWithoutANotch() = shoot(about = ON_A_MAC.copy(groups = setOf(SettingsGroup.NOTCH)))

    @Test
    fun panelAndBackupArePaused() {
        val backup = BackupState(User("me", "me@example.com"), problem = SyncProblem.PAUSED)
        shoot(
            AppSettings(panel = PanelSettings(isOn = true)),
            health = PanelHealth(isPaused = true),
            account = AccountState(backup)
        )
    }

    @Test
    fun loginHasEnded() {
        paparazzi.unsafeUpdateConfig(DeviceConfig.PIXEL_6A)
        shoot(
            AppSettings(theme = ThemeMode.LIGHT),
            account = AccountState(BackupState(User("me", null), problem = SyncProblem.SIGNED_OUT))
        )
    }

    @Test
    fun backupIsRunning() {
        paparazzi.unsafeUpdateConfig(DeviceConfig.PIXEL_6A)
        shoot(account = AccountState(BackupState(User("me", "me@example.com"), isRunning = true)))
    }

    @Test
    fun largestFont() {
        paparazzi.unsafeUpdateConfig(TALL.copy(screenHeight = 9000, fontScale = 2f))
        shoot()
    }

    @Test
    fun handleWithTheLargestFont() {
        paparazzi.unsafeUpdateConfig(TALL.copy(screenHeight = 12_000, fontScale = 2f))
        shoot(AppSettings(panel = PanelSettings(isOn = true)), health = PanelHealth())
    }

    private companion object {
        val ON_ANDROID = AboutApp(
            version = "1.0",
            hasWallpaperColors = true,
            handleCanHide = true,
            alarmsNeedPermission = true,
            recordsScreens = true
        )

        /** Without the groups in between, so that the usage is in the picture. */
        val WITH_USAGE =
            ON_ANDROID.copy(groups = setOf(SettingsGroup.EDGE_PANEL, SettingsGroup.USAGE))
        val ON_A_MAC = AboutApp(
            version = "1.0",
            hasWallpaperColors = false,
            handleCanHide = false,
            alarmsNeedPermission = false,
            recordsScreens = false,
            groups = SettingsGroup.entries.toSet() - SettingsGroup.EDGE_PANEL
        )

        /** High enough for the whole list. */
        val TALL = DeviceConfig.PIXEL_6A.copy(screenHeight = 4900)
    }
}
