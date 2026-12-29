package io.github.ezio4518.questline.update

import java.io.File
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ReleaseFeedTest {
    @get:Rule
    val folder = TemporaryFolder()

    @get:Rule
    internal val releases = FakeReleases()

    @Test
    fun theNewestVersionAndItsFileAreFound() {
        releases.publish(7)
        val target = File(folder.root, "7.apk")

        assertEquals(7, releases.feed.newest())
        releases.feed.download(7, target)

        assertEquals("the app 7", target.readText())
        assertEquals(listOf("7.apk"), folder.root.list()?.toList())
    }

    @Test
    fun aPageThatIsNoVersionIsNoRelease() {
        assertTrue(assertThrows(BadAnswer::class.java) { releases.feed.newest() }.isFinal)
        releases.newestIs("<html>Hotel Wi-Fi</html>")
        assertTrue(assertThrows(BadAnswer::class.java) { releases.feed.newest() }.isFinal)
    }

    @Test
    fun aServerInTroubleIsWorthAnotherTry() {
        releases.publish(7)
        releases.failWith(503)
        assertFalse(assertThrows(BadAnswer::class.java) { releases.feed.newest() }.isFinal)
    }

    @Test
    fun aMissingFileLeavesNothingBehind() {
        assertThrows(IOException::class.java) {
            releases.feed.download(8, File(folder.root, "8.apk"))
        }
        assertEquals(emptyList<String>(), folder.root.list()?.toList())
    }

    @Test
    fun aDownloadThatBreaksOffLeavesNothingBehind() {
        releases.publish(8)
        releases.breakOff(8)
        assertThrows(IOException::class.java) {
            releases.feed.download(8, File(folder.root, "8.apk"))
        }
        assertEquals(emptyList<String>(), folder.root.list()?.toList())
    }
}
