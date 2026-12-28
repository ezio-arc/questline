package io.github.ezio4518.questline.core.data

import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSUserDomainMask

/** On a Mac, every app of the user shares the parent folder, so Questline needs its own inside. */
private const val FOLDER_NAME = "Questline"

/** The folder that Apple's systems back up and don't show to the user. */
@OptIn(ExperimentalForeignApi::class)
internal fun appFolder(): String {
    val files = NSFileManager.defaultManager
    val parent = files.URLForDirectory(
        directory = NSApplicationSupportDirectory,
        inDomain = NSUserDomainMask,
        appropriateForURL = null,
        create = true,
        error = null
    )
    val folder = checkNotNull(parent?.path) { "There is no folder for the app's files" } +
        "/$FOLDER_NAME"
    val exists = files.createDirectoryAtPath(
        path = folder,
        withIntermediateDirectories = true,
        attributes = null,
        error = null
    )
    check(exists) { "The folder for the app's files can't be made" }
    return folder
}
