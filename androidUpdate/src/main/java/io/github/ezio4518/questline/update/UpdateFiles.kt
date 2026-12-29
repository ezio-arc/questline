package io.github.ezio4518.questline.update

import java.io.File

private const val ENDING = ".apk"

/** The downloaded versions. Each file has its version as its name. */
internal class UpdateFiles(private val folder: File) {
    fun of(version: Int) = File(folder, "$version$ENDING")

    fun newest(): Int? = folder.listFiles()?.mapNotNull(::versionOf)?.maxOrNull()

    /** Also deletes downloads that broke off. */
    fun keepOnly(isWanted: (Int) -> Boolean) {
        folder.listFiles()?.filterNot { file -> versionOf(file)?.let(isWanted) ?: false }
            ?.forEach { it.delete() }
    }

    fun makeRoomFor(version: Int): File {
        folder.mkdirs()
        return of(version)
    }
}

/** Null for a download that isn't complete. */
internal fun versionOf(file: File): Int? =
    file.name.takeIf { it.endsWith(ENDING) }?.removeSuffix(ENDING)?.toIntOrNull()
