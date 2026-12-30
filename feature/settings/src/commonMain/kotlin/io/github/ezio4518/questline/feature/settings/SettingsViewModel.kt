package io.github.ezio4518.questline.feature.settings

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.ezio4518.questline.core.data.CalendarFeed
import io.github.ezio4518.questline.core.data.CalendarState
import io.github.ezio4518.questline.core.data.LoginItem
import io.github.ezio4518.questline.core.data.NoticeCare
import io.github.ezio4518.questline.core.data.PanelCare
import io.github.ezio4518.questline.core.data.SettingsRepository
import io.github.ezio4518.questline.core.model.AppSettings
import io.github.ezio4518.questline.core.model.CalendarSnapshot
import io.github.ezio4518.questline.core.model.NoticeHealth
import io.github.ezio4518.questline.core.model.NoticeKind
import io.github.ezio4518.questline.core.model.PanelHealth
import io.github.ezio4518.questline.feature.components.asScreenState
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/** The parts of the settings that not every device has. */
enum class SettingsGroup { BACKUP, CALENDAR, NOTICES, EDGE_PANEL, NOTCH, USAGE }

/**
 * What the app knows about itself and the device.
 *
 * @property handleCanHide Android tells the handle about other apps only from Android 11 on.
 * @property alarmsNeedPermission from Android 12 on, the user has to allow alarms on the minute.
 * @property recordsScreens and reports crashes, as part of the usage that the user shares.
 * @property groups all but the notch on a phone.
 */
@Immutable
data class AboutApp(
    val version: String,
    val hasWallpaperColors: Boolean,
    val handleCanHide: Boolean,
    val alarmsNeedPermission: Boolean,
    val recordsScreens: Boolean,
    val groups: Set<SettingsGroup> = SettingsGroup.entries.toSet() - SettingsGroup.NOTCH
) {
    internal val isPhone: Boolean get() = SettingsGroup.EDGE_PANEL in groups

    internal val noticeKinds: List<NoticeKind>
        get() = NoticeKind.entries.filter { it != NoticeKind.PANEL_STOPPED || isPhone }
}

/**
 * @property notSaved the last change got lost, for example because the phone's storage is full.
 * @property hasNotch whether a display with a notch is connected to this Mac.
 */
@Immutable
data class SettingsState(
    val settings: AppSettings,
    val about: AboutApp,
    val notSaved: Boolean = false,
    val panelHealth: PanelHealth = PanelHealth(),
    val noticeHealth: NoticeHealth = NoticeHealth(),
    val calendar: CalendarState = CalendarState(CalendarSnapshot.Off),
    val startsAtLogin: Boolean = false,
    val hasNotch: Boolean = false
)

/**
 * A change is stored at once. There is no save button.
 *
 * @param loginItem only a Mac has one.
 * @param hasNotch only a Mac can have one, and it goes away while the lid is closed.
 */
class SettingsViewModel(
    private val repository: SettingsRepository,
    private val panelCare: PanelCare,
    private val noticeCare: NoticeCare,
    calendar: CalendarFeed,
    about: AboutApp,
    private val loginItem: LoginItem? = null,
    hasNotch: Flow<Boolean> = flowOf(false),
    worker: CoroutineDispatcher = Dispatchers.Default
) : ViewModel() {
    private val notSaved = MutableStateFlow(false)

    val state: StateFlow<SettingsState?> =
        combine(
            repository.settings,
            notSaved,
            panelCare.health,
            noticeCare.health,
            calendar.state
        ) { settings, notSaved, panel, notices, calendar ->
            SettingsState(settings, about, notSaved, panel, notices, calendar)
        }.combine(loginItem?.isOn ?: flowOf(false)) { state, startsAtLogin ->
            state.copy(startsAtLogin = startsAtLogin)
        }.combine(hasNotch) { state, hasNotch ->
            state.copy(hasNotch = hasNotch)
        }.asScreenState(viewModelScope, worker)

    fun askForPanel() = panelCare.askToShow()

    fun turnPanel(isOn: Boolean) {
        change { it.copy(panel = it.panel.answered(isOn)) }
        if (isOn && !panelCare.health.value.isAllowed) askForPanel()
    }

    fun openBatterySettings() = panelCare.openBatterySettings()

    fun openNotificationSettings() = noticeCare.openNotificationSettings()

    fun openAlarmSettings() = noticeCare.openAlarmSettings()

    fun startAtLogin(isOn: Boolean) {
        loginItem?.change(isOn)
    }

    fun checkDevice() {
        panelCare.check()
        noticeCare.check()
        loginItem?.check()
    }

    fun change(change: (AppSettings) -> AppSettings) {
        viewModelScope.launch { notSaved.value = !repository.update(change) }
    }
}
