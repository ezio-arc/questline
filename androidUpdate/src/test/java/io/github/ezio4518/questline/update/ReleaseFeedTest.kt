package io.github.ezio4518.questline.update

import com.sun.net.httpserver.HttpServer
import java.io.File
import java.io.IOException
import java.net.InetSocketAddress
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ReleaseFeedTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val pages = mutableMapOf<String, String>()
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/") { exchange ->
            val page = pages[exchange.requestURI.path]?.encodeToByteArray()
            exchange.sendResponseHeaders(if (page == null) 404 else 200, page?.size?.toLong() ?: -1)
            page?.let(exchange.responseBody::write)
            exchange.close()
        }
        start()
    }
    private val feed = ReleaseFeed("http://127.0.0.1:${server.address.port}/releases")

    @After
    fun stop() = server.stop(0)

    @Test
    fun theNewestVersionAndItsFileAreFound() {
        pages["/releases/latest/download/version.txt"] = "7\n"
        pages["/releases/download/v7/questline.apk"] = "the app"
        val target = File(folder.root, "7.apk")

        assertEquals(7, feed.newest())
        feed.download(7, target)

        assertEquals("the app", target.readText())
        assertEquals(listOf("7.apk"), folder.root.list()?.toList())
    }

    @Test
    fun aPageThatIsNoVersionCountsAsOffline() {
        assertThrows(IOException::class.java) { feed.newest() }
        pages["/releases/latest/download/version.txt"] = "<html>Hotel Wi-Fi</html>"
        assertThrows(IOException::class.java) { feed.newest() }
    }

    @Test
    fun aMissingFileLeavesNothingBehind() {
        val target = File(folder.root, "8.apk")
        assertThrows(IOException::class.java) { feed.download(8, target) }
        assertFalse(target.exists())
    }

    @Test
    fun onlyACompleteDownloadHasAVersion() {
        assertEquals(7, versionOf(File("7.apk")))
        assertEquals(null, versionOf(File("7.apk.part")))
    }
}
