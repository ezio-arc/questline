package io.github.ezio4518.questline.update

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class UpdateFilesTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val files by lazy { UpdateFiles(folder.root) }

    @Test
    fun onlyACompleteDownloadHasAVersion() {
        assertEquals(7, versionOf(File("7.apk")))
        assertEquals(null, versionOf(File("7.apk.part")))
    }

    @Test
    fun theNewestIsTheHighestNumber() {
        listOf("9.apk", "10.apk", "11.apk.part").forEach(folder::newFile)
        assertEquals(10, files.newest())
    }

    @Test
    fun whatIsNotWantedGoesAwayWithEveryHalfDownload() {
        listOf("7.apk", "8.apk", "8.apk.part").forEach(folder::newFile)
        files.keepOnly { it > 7 }
        assertEquals(listOf("8.apk"), folder.root.list()?.toList())
    }

    @Test
    fun aFolderThatIsNotThereIsEmpty() {
        val missing = UpdateFiles(File(folder.root, "missing"))
        missing.keepOnly { false }
        assertEquals(null, missing.newest())
    }
}
