package io.github.ezio4518.questline.feature.settings

/** @property onShow the rows were scrolled to, for a user who came because of a problem. */
class PanelActions(
    val onSwitch: (Boolean) -> Unit = {},
    val onAsk: () -> Unit = {},
    val onBatteryOpen: () -> Unit = {},
    val onShow: () -> Unit = {}
)
