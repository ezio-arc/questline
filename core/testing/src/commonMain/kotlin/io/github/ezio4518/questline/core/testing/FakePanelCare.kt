package io.github.ezio4518.questline.core.testing

import io.github.ezio4518.questline.core.data.PanelCare
import io.github.ezio4518.questline.core.model.PanelHealth
import kotlinx.coroutines.flow.MutableStateFlow

class FakePanelCare(health: PanelHealth = PanelHealth()) : PanelCare {
    override val health = MutableStateFlow(health)

    var checks = 0
        private set

    /** How often the phone was asked to show the panel. */
    var asks = 0
        private set

    override fun check() {
        checks++
    }

    override fun askToShow() {
        asks++
    }

    override fun openBatterySettings() = Unit
}
