package io.github.ezio4518.questline.update

import java.io.File

/** @property onInstall stands for Android, with all that can go wrong before it takes over. */
internal class FakePhone : UpdatePhone {
    override var now = 1_000_000L
    override var networkCost = NetworkCost.FREE
    override var isAllowed = true
    override var alwaysAsks = false
    override var isInUse = false
    var holdsTheVersion = true
    var onInstall: () -> Unit = {}
    val installed = mutableListOf<Int>()
    val said = mutableListOf<String>()

    override fun holds(file: File, version: Int) = holdsTheVersion

    override fun install(
        file: File,
        version: Int,
        isUserHere: Boolean,
        isStillWanted: () -> Boolean
    ): Boolean {
        check(file.exists())
        onInstall()
        return isStillWanted().also { if (it) installed += version }
    }

    override fun openPermission() {
        said += "permission"
    }

    override fun countAnswer() = Unit

    override fun sayNoRoom() {
        said += "no room"
    }
}

internal class FakeNotes : UpdateNotes {
    override var tried = 0
    override var refused = 0
    override var wasAsked = false
    override var waitsSince: Long? = null
}
