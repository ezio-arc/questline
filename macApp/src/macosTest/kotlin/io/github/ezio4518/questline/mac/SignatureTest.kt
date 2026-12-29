@file:OptIn(ExperimentalForeignApi::class)

package io.github.ezio4518.questline.mac

import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.uuid.Uuid
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSFileHandle
import platform.Foundation.NSFileManager
import platform.Foundation.NSString
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.closeFile
import platform.Foundation.create
import platform.Foundation.dataUsingEncoding
import platform.Foundation.fileHandleForUpdatingAtPath
import platform.Foundation.seekToEndOfFile
import platform.Foundation.seekToFileOffset
import platform.Foundation.stringWithContentsOfFile
import platform.Foundation.writeData
import platform.Foundation.writeToFile

/** Two programs of macOS stand in for two apps, because a test has no key to sign one with. */
private const val APP = "/usr/bin/true"
private const val ANOTHER = "/usr/bin/false"

class SignatureTest {
    private val files = NSFileManager.defaultManager
    private val folder = "${NSTemporaryDirectory()}/${Uuid.random()}"

    init {
        files.createDirectoryAtPath("$folder/new", true, null, null)
    }

    @AfterTest
    fun cleanUp() {
        files.removeItemAtPath(folder, null)
    }

    private fun write(text: String, path: String) =
        NSString.create(string = text).writeToFile(path, true, NSUTF8StringEncoding, null)

    private fun read(path: String) =
        NSString.stringWithContentsOfFile(path, NSUTF8StringEncoding, null)

    @Test
    fun aCopyOfTheSameAppIsWelcome() {
        files.copyItemAtPath(APP, "$folder/copy", null)
        assertTrue(isSignedLikeThis("$folder/copy", own = APP))
    }

    @Test
    fun anotherAppOfTheSameSignerIsNot() = assertFalse(isSignedLikeThis(ANOTHER, own = APP))

    @Test
    fun anAppThatSomebodyChangedIsNot() {
        files.copyItemAtPath(APP, "$folder/copy", null)
        val file = NSFileHandle.fileHandleForUpdatingAtPath("$folder/copy")!!
        file.seekToFileOffset(file.seekToEndOfFile() / 2uL)
        file.writeData(
            NSString.create(string = "changed").dataUsingEncoding(NSUTF8StringEncoding)!!
        )
        file.closeFile()
        assertFalse(isSignedLikeThis("$folder/copy", own = APP))
    }

    @Test
    fun somethingWithoutASignatureIsNot() {
        write("not an app", "$folder/copy")
        assertFalse(isSignedLikeThis("$folder/copy", own = APP))
    }

    @Test
    fun theNewAppTakesThePlaceOfTheOldOne() {
        write("old", "$folder/app")
        write("new", "$folder/new/app")
        assertEquals(Swap.DONE, files.swap("$folder/app", "$folder/new/app"))
        assertEquals("new", read("$folder/app"))
        assertFalse(files.fileExistsAtPath("$folder/new"))
    }

    @Test
    fun theOldAppComesBackWhenTheNewOneIsGone() {
        write("old", "$folder/app")
        assertEquals(Swap.UNDONE, files.swap("$folder/app", "$folder/new/app"))
        assertEquals("old", read("$folder/app"))
    }

    @Test
    fun nothingIsDeletedWhenTheOldAppCannotMove() {
        write("new", "$folder/new/app")
        assertEquals(Swap.UNDONE, files.swap("$folder/gone/app", "$folder/new/app"))
        assertTrue(files.fileExistsAtPath("$folder/new"))
    }
}
