package io.github.ezio4518.questline.feature.settings

import androidx.compose.runtime.Composable
import io.github.ezio4518.questline.core.model.NotchSettings
import io.github.ezio4518.questline.core.words.MacTexts
import io.github.ezio4518.questline.feature.components.RowGroup
import io.github.ezio4518.questline.feature.components.SwitchRow

/** Without a notch, there is nothing for its switches to change. */
@Composable
internal fun NotchRows(
    state: SettingsState,
    onChange: OnChange,
    onStartAtLoginChange: (Boolean) -> Unit
) {
    val notch = state.settings.notch
    fun change(change: (NotchSettings) -> NotchSettings) =
        onChange { it.copy(notch = change(it.notch)) }
    RowGroup(MacTexts.settings(state.hasNotch)) {
        if (state.hasNotch) {
            SwitchRow(
                title = MacTexts.SHOWS_DAY,
                checked = notch.showsDay,
                onCheckedChange = { on -> change { it.copy(showsDay = on) } },
                detail = MacTexts.SHOWS_DAY_DETAIL
            )
            SwitchRow(
                title = MacTexts.IN_FULL_SCREEN,
                checked = notch.opensInFullScreen,
                onCheckedChange = { on -> change { it.copy(opensInFullScreen = on) } },
                detail = MacTexts.IN_FULL_SCREEN_DETAIL
            )
        }
        SwitchRow(
            title = MacTexts.AT_LOGIN,
            checked = state.startsAtLogin,
            onCheckedChange = onStartAtLoginChange,
            detail = MacTexts.AT_LOGIN_DETAIL
        )
    }
}
