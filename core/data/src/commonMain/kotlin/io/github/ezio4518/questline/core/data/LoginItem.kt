package io.github.ezio4518.questline.core.data

import kotlinx.coroutines.flow.StateFlow

/** Port for the start of the app after the login to a Mac. */
interface LoginItem {
    val isOn: StateFlow<Boolean>

    /** The user can change it outside of the app too, so this is for every return to it. */
    fun check()

    fun change(isOn: Boolean)
}
