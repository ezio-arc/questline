package io.github.ezio4518.questline.update

import android.content.pm.PackageInstaller
import io.github.ezio4518.questline.core.model.UpdateStep

internal const val WAIT_FOR_WIFI_MS = 3L * 24 * 60 * 60 * 1000

/** What has to happen with a new version. */
internal enum class NextMove { NOTHING, ALLOW, CONFIRM, INSTALL }

/**
 * @param version that is ready, or null.
 * @param alwaysAsks Android wants an answer for every version.
 * @param tried the version that already had its try. Play Protect can have asked then and got no
 * yes, and a second try would open the same question out of nowhere.
 */
internal fun nextMove(
    version: Int?,
    isAllowed: Boolean,
    alwaysAsks: Boolean,
    tried: Int
): NextMove = when {
    version == null -> NextMove.NOTHING
    !isAllowed -> NextMove.ALLOW
    alwaysAsks || version == tried -> NextMove.CONFIRM
    else -> NextMove.INSTALL
}

/** @param wasAsked one look at the screen of the phone is enough. After that, Settings has the way. */
internal fun NextMove.step(wasAsked: Boolean): UpdateStep? = when (this) {
    NextMove.ALLOW -> UpdateStep.ALLOW.takeIf { !wasAsked }
    NextMove.CONFIRM -> UpdateStep.CONFIRM
    NextMove.NOTHING, NextMove.INSTALL -> null
}

internal enum class InstallAnswer {
    /** Android would say no to this file again. */
    REFUSED,

    /** Nobody was asked, and the reason can go away. */
    LATER,

    /** From now on it is up to the user. */
    UP_TO_USER
}

/** @param status one of the `STATUS_` numbers of [PackageInstaller]. */
internal fun installAnswer(status: Int): InstallAnswer = when (status) {
    PackageInstaller.STATUS_FAILURE_BLOCKED,
    PackageInstaller.STATUS_FAILURE_CONFLICT,
    PackageInstaller.STATUS_FAILURE_INCOMPATIBLE,
    PackageInstaller.STATUS_FAILURE_INVALID -> InstallAnswer.REFUSED

    PackageInstaller.STATUS_FAILURE_STORAGE,
    PackageInstaller.STATUS_FAILURE_TIMEOUT -> InstallAnswer.LATER

    else -> InstallAnswer.UP_TO_USER
}

internal enum class NetworkCost { FREE, PAID, ROAMING }

/** @param waitedMs below 0 when somebody set the clock back. */
internal fun mayDownload(cost: NetworkCost, waitedMs: Long): Boolean = when (cost) {
    NetworkCost.FREE -> true
    NetworkCost.PAID -> waitedMs !in 0 until WAIT_FOR_WIFI_MS
    NetworkCost.ROAMING -> false
}
