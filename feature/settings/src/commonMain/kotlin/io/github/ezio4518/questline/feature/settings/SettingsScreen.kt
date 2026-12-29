package io.github.ezio4518.questline.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import io.github.ezio4518.questline.core.model.AppSettings
import io.github.ezio4518.questline.core.model.CalendarProblem
import io.github.ezio4518.questline.core.model.Intro
import io.github.ezio4518.questline.core.model.Settings
import io.github.ezio4518.questline.core.model.ThemeMode
import io.github.ezio4518.questline.core.model.WordingMode
import io.github.ezio4518.questline.core.words.ExportTexts
import io.github.ezio4518.questline.core.words.SettingsTexts
import io.github.ezio4518.questline.core.words.UpdateTexts
import io.github.ezio4518.questline.core.words.onboarding
import io.github.ezio4518.questline.core.words.settings
import io.github.ezio4518.questline.feature.components.ChoiceRow
import io.github.ezio4518.questline.feature.components.DayRows
import io.github.ezio4518.questline.feature.components.Notice
import io.github.ezio4518.questline.feature.components.QuestlineIcons
import io.github.ezio4518.questline.feature.components.RowGroup
import io.github.ezio4518.questline.feature.components.ScreenHeader
import io.github.ezio4518.questline.feature.components.SwitchRow
import io.github.ezio4518.questline.feature.components.ValueRow
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import io.github.ezio4518.questline.feature.components.theme.Spacing

internal typealias OnChange = ((AppSettings) -> AppSettings) -> Unit

/**
 * @param showsPanelFirst for a user who comes because of a problem with the panel.
 * @param onUpdatesAllow null while the app may update itself, or never does.
 */
@Composable
fun SettingsScreen(
    state: SettingsState,
    onChange: ((AppSettings) -> AppSettings) -> Unit,
    panelActions: PanelActions,
    onNoticesOpen: () -> Unit,
    onAlarmsOpen: () -> Unit,
    onCalendarConnect: () -> Unit,
    onCalendarFix: (CalendarProblem) -> Unit,
    modifier: Modifier = Modifier,
    account: AccountState = AccountState(),
    accountActions: AccountActions = AccountActions(),
    connectionRows: @Composable () -> Unit = {},
    onExport: (ExportFormat) -> Unit = {},
    onStartAtLoginChange: (Boolean) -> Unit = {},
    showsPanelFirst: Boolean = false,
    onUpdatesAllow: (() -> Unit)? = null,
    messageBar: @Composable () -> Unit = {}
) {
    val words = QuestlineTheme.words
    val texts = remember(words) { words.settings }
    val groups = state.about.groups
    Scaffold(
        modifier = modifier,
        snackbarHost = { Bottom(state.notSaved, messageBar) }
    ) { insets ->
        Column(
            modifier = Modifier
                .padding(insets)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.xl, vertical = Spacing.l),
            verticalArrangement = Arrangement.spacedBy(Spacing.xl)
        ) {
            ScreenHeader(SettingsTexts.TITLE)
            if (SettingsGroup.BACKUP in groups) AccountRows(account, accountActions)
            connectionRows()
            DayRows(state.settings.rules, onChange = { onChange.rules(it) })
            Behaviour(state.settings.rules, texts, onChange)
            if (SettingsGroup.CALENDAR in groups) {
                CalendarRows(
                    isOn = state.settings.calendar.isOn,
                    calendar = state.calendar,
                    onChange = onChange,
                    onConnect = onCalendarConnect,
                    onFix = onCalendarFix
                )
            }
            if (SettingsGroup.NOTICES in groups) {
                NoticeRows(
                    health = state.noticeHealth,
                    kinds = state.about.noticeKinds,
                    muted = state.settings.mutedNotices,
                    alarmsNeedPermission = state.about.alarmsNeedPermission,
                    onChange = onChange,
                    onOpen = onNoticesOpen,
                    onAlarmsOpen = onAlarmsOpen
                )
            }
            if (SettingsGroup.EDGE_PANEL in groups) {
                PanelRows(state, onChange, panelActions, comesFirst = showsPanelFirst)
            }
            if (SettingsGroup.NOTCH in groups) {
                NotchRows(state.settings.notch, state.startsAtLogin, onChange, onStartAtLoginChange)
            }
            Appearance(state.settings, state.about.hasWallpaperColors, texts, onChange)
            DataRows(
                shareUsage = state.settings.shareUsage.takeIf { SettingsGroup.USAGE in groups },
                recordsScreens = state.about.recordsScreens,
                texts = texts,
                onChange = onChange,
                onExport = onExport
            )
            About(state.about, texts, onChange, onUpdatesAllow)
        }
    }
}

/** The list can be scrolled to any place, but this stays in sight. */
@Composable
private fun Bottom(notSaved: Boolean, messageBar: @Composable () -> Unit) =
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        if (notSaved) {
            Notice(
                text = QuestlineTheme.words.notSaved,
                icon = QuestlineIcons.Warning,
                modifier = Modifier
                    .padding(horizontal = Spacing.l)
                    .semantics { liveRegion = LiveRegionMode.Polite }
            )
        }
        messageBar()
    }

private fun OnChange.rules(change: (Settings) -> Settings) =
    invoke { it.copy(rules = change(it.rules)) }

@Composable
private fun Behaviour(settings: Settings, texts: SettingsTexts, onChange: OnChange) {
    RowGroup(texts.behaviour) {
        SwitchRow(
            title = texts.escalation,
            checked = settings.escalation,
            onCheckedChange = { on -> onChange.rules { it.copy(escalation = on) } },
            detail = texts.escalationDetail
        )
        SwitchRow(
            title = texts.autoRollover,
            checked = settings.autoRollover,
            onCheckedChange = { on -> onChange.rules { it.copy(autoRollover = on) } },
            detail = texts.autoRolloverDetail
        )
    }
}

@Composable
private fun Appearance(
    settings: AppSettings,
    hasWallpaperColors: Boolean,
    texts: SettingsTexts,
    onChange: OnChange
) {
    RowGroup(texts.appearance) {
        ChoiceRow(
            title = texts.theme,
            choices = ThemeMode.entries,
            chosen = settings.theme,
            onChoose = { theme -> onChange { it.copy(theme = theme) } },
            label = texts::theme
        )
        if (hasWallpaperColors) {
            SwitchRow(
                title = texts.wallpaperColors,
                checked = settings.wallpaperColors,
                onCheckedChange = { on -> onChange { it.copy(wallpaperColors = on) } },
                detail = texts.wallpaperColorsDetail
            )
        }
        ChoiceRow(
            title = texts.wording,
            choices = WordingMode.entries,
            chosen = settings.wording,
            onChoose = { wording -> onChange { it.copy(wording = wording) } },
            label = texts::wording
        )
    }
}

/** @param shareUsage null for an app that reports nothing. */
@Composable
private fun DataRows(
    shareUsage: Boolean?,
    recordsScreens: Boolean,
    texts: SettingsTexts,
    onChange: OnChange,
    onExport: (ExportFormat) -> Unit
) {
    RowGroup(texts.data) {
        ValueRow(
            title = ExportTexts.CSV,
            value = "",
            onClick = { onExport(ExportFormat.CSV) },
            detail = ExportTexts.CSV_DETAIL
        )
        ValueRow(
            title = ExportTexts.JSON,
            value = "",
            onClick = { onExport(ExportFormat.JSON) },
            detail = ExportTexts.JSON_DETAIL
        )
        if (shareUsage != null) {
            SwitchRow(
                title = texts.shareUsage,
                checked = shareUsage,
                onCheckedChange = { on -> onChange { it.copy(shareUsage = on) } },
                detail = if (recordsScreens) {
                    texts.shareUsageDetail
                } else {
                    texts.shareUsageDetailWithoutRecordings
                }
            )
        }
    }
}

@Composable
private fun About(
    about: AboutApp,
    texts: SettingsTexts,
    onChange: OnChange,
    onUpdatesAllow: (() -> Unit)?
) {
    val words = QuestlineTheme.words
    RowGroup(texts.about) {
        ValueRow(
            title = words.onboarding.again,
            value = "",
            onClick = { onChange { it.copy(intro = Intro.OPEN_AGAIN) } },
            detail = words.onboarding.againDetail
        )
        if (onUpdatesAllow != null) {
            ValueRow(
                title = UpdateTexts.TITLE,
                value = UpdateTexts.OFF,
                onClick = onUpdatesAllow,
                detail = UpdateTexts.OFF_DETAIL
            )
        }
        Text(
            text = texts.version(about.version),
            modifier = Modifier.padding(Spacing.l),
            style = MaterialTheme.typography.bodyLarge
        )
    }
}

@Preview
@Composable
private fun SettingsPreview() {
    QuestlineTheme {
        SettingsScreen(
            state = SettingsState(
                AppSettings(),
                AboutApp(
                    version = "1.0",
                    hasWallpaperColors = true,
                    handleCanHide = true,
                    alarmsNeedPermission = true,
                    recordsScreens = true
                )
            ),
            onChange = {},
            panelActions = PanelActions(),
            onNoticesOpen = {},
            onAlarmsOpen = {},
            onCalendarConnect = {},
            onCalendarFix = {}
        )
    }
}
