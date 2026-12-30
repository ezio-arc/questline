@file:OptIn(ExperimentalForeignApi::class)

package io.github.ezio4518.questline.mac

import io.github.ezio4518.questline.core.data.LoginItem
import io.github.ezio4518.questline.core.logging.Logger
import io.github.ezio4518.questline.core.logging.warn
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import platform.ServiceManagement.SMAppService
import platform.ServiceManagement.SMAppServiceStatus

private enum class LoginItemEvent { LOGIN_ITEM_NOT_CHANGED }

/** macOS keeps the list, and the user can change it in System Settings too. */
class LoginItemOnMac(private val logger: Logger) : LoginItem {
    private val app = SMAppService.mainAppService
    private val mutableIsOn = MutableStateFlow(read())

    override val isOn: StateFlow<Boolean> = mutableIsOn

    override fun check() {
        mutableIsOn.value = read()
    }

    override fun change(isOn: Boolean) {
        val isDone =
            if (isOn) app.registerAndReturnError(null) else app.unregisterAndReturnError(null)
        if (!isDone) logger.warn(LoginItemEvent.LOGIN_ITEM_NOT_CHANGED)
        // Only the user can take back a no from the System Settings.
        val isForbidden = app.status == SMAppServiceStatus.SMAppServiceStatusRequiresApproval
        if (isOn && isForbidden) SMAppService.openSystemSettingsLoginItems()
        check()
    }

    private fun read() = app.status == SMAppServiceStatus.SMAppServiceStatusEnabled
}
