package io.github.ezio4518.questline.update

import android.content.Context
import android.content.pm.PackageInstaller
import io.github.ezio4518.questline.core.analytics.PermissionAnswers
import io.github.ezio4518.questline.core.logging.LogFields
import io.github.ezio4518.questline.core.logging.Logger
import io.github.ezio4518.questline.core.logging.debug
import io.github.ezio4518.questline.core.logging.error
import io.github.ezio4518.questline.core.logging.warn
import io.github.ezio4518.questline.core.model.UpdateStep
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private enum class Event {
    UPDATE_FOUND,
    UPDATE_BROKEN,
    UPDATE_NOT_LOADED,
    UPDATE_INSTALLING,
    UPDATE_NOT_WRITTEN,
    UPDATE_FAILED,
    UPDATE_REFUSED
}

private enum class Field { VERSION, STATUS }

/** Its type gives the failure a report of its own. The status is in the line before it. */
internal class InstallFailed : Exception()

/**
 * Brings each new release on the phone. Android installs it only when it has the same signature as
 * this app, so a wrong file does nothing.
 *
 * @param installed the version code of this app.
 */
class Updates internal constructor(
    private val phone: UpdatePhone,
    private val notes: UpdateNotes,
    private val files: UpdateFiles,
    private val feed: ReleaseFeed,
    installed: Int,
    private val logger: Logger
) {
    private val next = NextVersion(phone, notes, files, installed, logger)
    private val oneByOne = Mutex()
    private val currentStep = MutableStateFlow<UpdateStep?>(null)
    private val currentlyAllowed = MutableStateFlow(true)

    /** Null also when a new version is ready that needs nobody. */
    val step: StateFlow<UpdateStep?> = currentStep.asStateFlow()

    /** Whether the user lets this app install something. */
    val isAllowed: StateFlow<Boolean> = currentlyAllowed.asStateFlow()

    /** @return false when the network or the disk failed, so that it can work a bit later. */
    internal suspend fun download(): Boolean = onDisk {
        files.keepOnly(next::isWanted)
        try {
            val newest = feed.newest()
            files.keepOnly { it == newest }
            if (next.isWanted(newest) &&
                files.newest() == null
            ) {
                fetch(newest)
            } else {
                notes.waitsSince = null
            }
            true
        } catch (answer: BadAnswer) {
            val status: LogFields.() -> Unit = { put(Field.STATUS, answer.code) }
            if (answer.isFinal) {
                logger.error(Event.UPDATE_BROKEN, answer, status)
            } else {
                logger.warn(Event.UPDATE_NOT_LOADED, answer, status)
            }
            answer.isFinal
        } catch (failure: IOException) {
            logger.warn(Event.UPDATE_NOT_LOADED, failure)
            false
        }
    }.also { refresh() }

    private fun fetch(version: Int) {
        logger.debug(Event.UPDATE_FOUND) { put(Field.VERSION, version) }
        val since = notes.waitsSince ?: phone.now.also { notes.waitsSince = it }
        if (!mayDownload(phone.networkCost, waitedMs = phone.now - since)) return
        val file = files.makeRoomFor(version)
        feed.download(version, file)
        notes.waitsSince = null
        if (!phone.holds(file, version)) {
            next.refuse(version, PackageInstaller.STATUS_FAILURE_INVALID)
        }
    }

    /** For every return to the app, because Android doesn't say when the user allowed it. */
    suspend fun look() {
        phone.countAnswer()
        refresh()
    }

    private suspend fun refresh() {
        currentlyAllowed.value = phone.isAllowed
        currentStep.value = onDisk { next.move().step(notes.wasAsked) }
    }

    /** @return false when somebody uses the app right now, or the disk is full. */
    internal suspend fun installQuietly(): Boolean = onDisk {
        val version = next.ready()
        if (version == null || next.move() != NextMove.INSTALL) return@onDisk true
        !phone.isInUse && install(version, isUserHere = false)
    }.also { refresh() }

    /** The user tapped on what [step] says. */
    suspend fun goOn() {
        when (step.value) {
            UpdateStep.ALLOW -> askToAllow()

            UpdateStep.CONFIRM -> {
                val isWritten = onDisk {
                    next.ready()?.let { install(it, isUserHere = true) } ?: true
                }
                if (!isWritten) phone.sayNoRoom()
            }

            UpdateStep.BY_HAND, null -> Unit
        }
    }

    suspend fun askToAllow() {
        phone.openPermission()
        // Not in line behind a download, which can take minutes.
        withContext(Dispatchers.IO) { notes.wasAsked = true }
    }

    /** An install that Android didn't finish. */
    internal suspend fun answered(version: Int, status: Int, isUserHere: Boolean) {
        onDisk {
            when (installAnswer(status)) {
                InstallAnswer.REFUSED -> next.refuse(version, status)

                InstallAnswer.LATER -> {
                    logger.warn(Event.UPDATE_FAILED) { put(Field.STATUS, status) }
                    if (!isUserHere) notes.tried = 0
                }

                InstallAnswer.UP_TO_USER -> if (status == PackageInstaller.STATUS_FAILURE) {
                    logger.error(Event.UPDATE_FAILED, InstallFailed()) { put(Field.STATUS, status) }
                }
            }
        }
        if (isUserHere && status == PackageInstaller.STATUS_FAILURE_STORAGE) phone.sayNoRoom()
        refresh()
    }

    private fun install(version: Int, isUserHere: Boolean): Boolean {
        logger.debug(Event.UPDATE_INSTALLING) { put(Field.VERSION, version) }
        return try {
            phone.install(files.of(version), version, isUserHere) {
                val isFree = isUserHere || !phone.isInUse
                // Last, so that a full disk doesn't use up the only quiet try. Not after it, because
                // Android can end the app before the note is on the disk.
                if (isFree) notes.tried = version
                isFree
            }
        } catch (full: IOException) {
            logger.warn(Event.UPDATE_NOT_WRITTEN, full)
            false
        } catch (_: SecurityException) {
            next.refuse(version, PackageInstaller.STATUS_FAILURE_BLOCKED)
            true
        }
    }

    private suspend fun <T> onDisk(work: () -> T): T =
        withContext(Dispatchers.IO) { oneByOne.withLock { work() } }
}

/** The version on this phone that can replace the running one. */
private class NextVersion(
    private val phone: UpdatePhone,
    private val notes: UpdateNotes,
    private val files: UpdateFiles,
    private val installed: Int,
    private val logger: Logger
) {
    fun isWanted(version: Int) = version > installed && version != notes.refused

    fun ready(): Int? = files.newest()?.takeIf(::isWanted)

    fun move() = nextMove(ready(), phone.isAllowed, phone.alwaysAsks, notes.tried)

    fun refuse(version: Int, status: Int) {
        logger.error(Event.UPDATE_REFUSED, InstallFailed()) {
            put(Field.VERSION, version)
            put(Field.STATUS, status)
        }
        notes.refused = version
        files.keepOnly(::isWanted)
    }
}

/** @param isPanelInUse an install ends the app, so it waits until nobody needs the panel. */
fun updatesOnAndroid(
    context: Context,
    feed: ReleaseFeed,
    installed: Int,
    logger: Logger,
    answers: PermissionAnswers,
    isPanelInUse: () -> Boolean
): Updates = Updates(
    phone = UpdatesOnAndroid(context, answers, isPanelInUse),
    notes = StoredUpdateNotes(context),
    files = UpdateFiles(File(context.noBackupFilesDir, "updates")),
    feed = feed,
    installed = installed,
    logger = logger
)
