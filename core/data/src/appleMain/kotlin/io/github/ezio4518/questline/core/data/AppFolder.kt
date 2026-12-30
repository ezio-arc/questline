@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package io.github.ezio4518.questline.core.data

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSError
import platform.Foundation.NSFileManager
import platform.Foundation.NSUserDomainMask

/** On a Mac, every app of the user shares the parent folder, so Questline needs its own inside. */
private const val FOLDER_NAME = "Questline"

/** The folder that Apple's systems back up and don't show to the user. */
fun appFolder(): String {
    val files = NSFileManager.defaultManager
    val parent = explained("There is no folder for the app's files") { error ->
        files.URLForDirectory(
            directory = NSApplicationSupportDirectory,
            inDomain = NSUserDomainMask,
            appropriateForURL = null,
            create = true,
            error = error
        )?.path
    }
    val folder = "$parent/$FOLDER_NAME"
    explained("The folder for the app's files can't be made") { error ->
        files.createDirectoryAtPath(
            path = folder,
            withIntermediateDirectories = true,
            attributes = null,
            error = error
        ).takeIf { it }
    }
    return folder
}

/** Runs [call], and throws with [problem] and what the system says about it when that gives null. */
private fun <T : Any> explained(
    problem: String,
    call: (error: CPointer<ObjCObjectVar<NSError?>>) -> T?
): T = memScoped {
    val error = alloc<ObjCObjectVar<NSError?>>()
    checkNotNull(call(error.ptr)) { "$problem: ${error.value?.localizedDescription}" }
}
