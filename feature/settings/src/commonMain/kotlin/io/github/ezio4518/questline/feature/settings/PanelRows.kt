package io.github.ezio4518.questline.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import io.github.ezio4518.questline.core.model.HandleColor
import io.github.ezio4518.questline.core.model.HandleSettings
import io.github.ezio4518.questline.core.model.PanelHealth
import io.github.ezio4518.questline.core.model.PanelProblem
import io.github.ezio4518.questline.core.model.PanelSettings
import io.github.ezio4518.questline.core.model.PanelSide
import io.github.ezio4518.questline.core.words.PanelTexts
import io.github.ezio4518.questline.feature.components.ChoiceRow
import io.github.ezio4518.questline.feature.components.Notice
import io.github.ezio4518.questline.feature.components.QuestlineIcons
import io.github.ezio4518.questline.feature.components.RowGroup
import io.github.ezio4518.questline.feature.components.SliderRow
import io.github.ezio4518.questline.feature.components.SwitchRow
import io.github.ezio4518.questline.feature.components.ValueRow
import io.github.ezio4518.questline.feature.components.theme.Spacing

/**
 * The switch of the edge panel, and the handle once there is one to look at.
 *
 * @param comesFirst scrolls to the switch and to what is wrong.
 */
@Composable
internal fun PanelRows(
    state: SettingsState,
    onChange: OnChange,
    actions: PanelActions,
    comesFirst: Boolean
) {
    val panel = state.settings.panel
    val health = state.panelHealth
    val hasHandle = panel.isOn && health.isAllowed
    val place = remember { BringIntoViewRequester() }
    val onShow by rememberUpdatedState(actions.onShow)
    if (comesFirst) {
        LaunchedEffect(place) {
            // Before the first frame, the rows have no place yet.
            withFrameNanos {}
            place.bringIntoView()
            onShow()
        }
    }
    Column(
        modifier = Modifier.bringIntoViewRequester(place),
        verticalArrangement = Arrangement.spacedBy(Spacing.xl)
    ) {
        PanelSwitch(panel.isOn, health, actions.onSwitch, actions.onAsk)
        if (hasHandle && health.wasStopped) Health(health, actions.onBatteryOpen)
    }
    if (hasHandle) {
        RowGroup(PanelTexts.HANDLE) {
            Place(panel.handle, onChange, hasTouchWidth = !health.isFoundByTouch)
            Look(panel.handle, onChange)
            if (state.about.handleCanHide) Hiding(panel, onChange)
        }
        if (!health.wasStopped) Health(health, actions.onBatteryOpen)
    }
}

@Composable
private fun PanelSwitch(
    isOn: Boolean,
    health: PanelHealth,
    onSwitch: (Boolean) -> Unit,
    onAsk: () -> Unit
) {
    RowGroup(PanelTexts.TITLE) {
        SwitchRow(
            title = PanelTexts.TITLE,
            checked = isOn,
            onCheckedChange = onSwitch,
            detail = PanelTexts.DETAIL
        )
        if (isOn && health.isPaused) {
            PanelTexts.problem(PanelProblem.PAUSED)?.let {
                Notice(it, QuestlineIcons.Warning, Modifier.padding(Spacing.l))
            }
        }
        if (isOn && !health.isAllowed) {
            Notice(
                text = PanelTexts.NOT_ALLOWED,
                icon = QuestlineIcons.Warning,
                modifier = Modifier
                    .clickable(role = Role.Button, onClick = onAsk)
                    .padding(Spacing.l)
            )
        }
    }
}

@Composable
private fun Health(health: PanelHealth, onBatteryOpen: () -> Unit) {
    RowGroup(PanelTexts.HEALTH) {
        if (health.wasStopped) {
            PanelTexts.problem(PanelProblem.STOPPED)?.let {
                Notice(it, QuestlineIcons.Warning, Modifier.padding(Spacing.l))
            }
        }
        ValueRow(
            title = PanelTexts.BATTERY,
            value = if (health.isSpared) PanelTexts.SPARED else PanelTexts.LIMITED,
            onClick = onBatteryOpen,
            detail =
                if (health.needsSteps) {
                    PanelTexts.batterySteps(health.brand)
                } else {
                    PanelTexts.SPARED_DETAIL
                }
        )
    }
}

private fun OnChange.panel(change: (PanelSettings) -> PanelSettings) =
    invoke { it.copy(panel = change(it.panel)) }

private fun OnChange.handle(change: (HandleSettings) -> HandleSettings) =
    panel { it.copy(handle = change(it.handle)) }

@Composable
private fun Place(handle: HandleSettings, onChange: OnChange, hasTouchWidth: Boolean) {
    ChoiceRow(
        title = PanelTexts.SIDE,
        choices = PanelSide.entries,
        chosen = handle.side,
        onChoose = { side -> onChange.handle { it.copy(side = side) } },
        label = PanelTexts::side
    )
    SliderRow(
        title = PanelTexts.POSITION,
        value = handle.position,
        range = HandleSettings.POSITIONS,
        onValueChange = { position -> onChange.handle { it.copy(position = position) } },
        text = PanelTexts::percent
    )
    SliderRow(
        title = PanelTexts.LENGTH,
        value = handle.length,
        range = HandleSettings.LENGTHS,
        onValueChange = { length -> onChange.handle { it.copy(length = length) } },
        text = PanelTexts::size
    )
    if (hasTouchWidth) {
        SliderRow(
            title = PanelTexts.TOUCH_WIDTH,
            value = handle.touchWidth,
            range = HandleSettings.TOUCH_WIDTHS,
            onValueChange = { width -> onChange.handle { it.copy(touchWidth = width) } },
            text = PanelTexts::size
        )
    }
}

@Composable
private fun Look(handle: HandleSettings, onChange: OnChange) {
    SliderRow(
        title = PanelTexts.VISIBLE_WIDTH,
        value = handle.visibleWidth,
        range = HandleSettings.VISIBLE_WIDTHS,
        onValueChange = { width -> onChange.handle { it.copy(visibleWidth = width) } },
        text = PanelTexts::size
    )
    SliderRow(
        title = PanelTexts.OPACITY,
        value = handle.opacity,
        range = HandleSettings.OPACITIES,
        onValueChange = { opacity -> onChange.handle { it.copy(opacity = opacity) } },
        text = PanelTexts::percent
    )
    ChoiceRow(
        title = PanelTexts.COLOR,
        choices = HandleColor.entries,
        chosen = handle.color,
        onChoose = { color -> onChange.handle { it.copy(color = color) } },
        label = PanelTexts::color
    )
}

@Composable
private fun Hiding(panel: PanelSettings, onChange: OnChange) {
    SwitchRow(
        title = PanelTexts.HIDE_WITH_KEYBOARD,
        checked = panel.hideWithKeyboard,
        onCheckedChange = { on -> onChange.panel { it.copy(hideWithKeyboard = on) } }
    )
    SwitchRow(
        title = PanelTexts.HIDE_IN_FULL_SCREEN,
        checked = panel.hideInFullScreen,
        onCheckedChange = { on -> onChange.panel { it.copy(hideInFullScreen = on) } }
    )
}
