package io.github.ezio4518.questline.feature.settings

import androidx.compose.runtime.Composable
import io.github.ezio4518.questline.core.model.NotchSettings
import io.github.ezio4518.questline.core.words.MacTexts
import io.github.ezio4518.questline.feature.components.RowGroup
import io.github.ezio4518.questline.feature.components.SwitchRow

@Composable
internal fun NotchRows(
    settings: NotchSettings,
    startsAtLogin: Boolean,
    onChange: OnChange,
    onStartAtLoginChange: (Boolean) -> Unit
) {
    fun change(change: (NotchSettings) -> NotchSettings) =
        onChange { it.copy(notch = change(it.notch)) }
    RowGroup(MacTexts.NOTCH) {
        SwitchRow(
            title = MacTexts.SHOWS_DAY,
            checked = settings.showsDay,
            onCheckedChange = { on -> change { it.copy(showsDay = on) } },
            detail = MacTexts.SHOWS_DAY_DETAIL
        )
        SwitchRow(
            title = MacTexts.IN_FULL_SCREEN,
            checked = settings.opensInFullScreen,
            onCheckedChange = { on -> change { it.copy(opensInFullScreen = on) } },
            detail = MacTexts.IN_FULL_SCREEN_DETAIL
        )
        SwitchRow(
            title = MacTexts.AT_LOGIN,
            checked = startsAtLogin,
            onCheckedChange = onStartAtLoginChange,
            detail = MacTexts.AT_LOGIN_DETAIL
        )
    }
}
