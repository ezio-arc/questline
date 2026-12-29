package io.github.ezio4518.questline.update

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import org.junit.rules.ExternalResource

/** The releases of a test, on a real server. */
internal class FakeReleases : ExternalResource() {
    private val pages = mutableMapOf<String, String>()
    private var error: Int? = null
    private var brokenOff: String? = null
    private lateinit var server: HttpServer
    lateinit var feed: ReleaseFeed
        private set

    var downloads = 0
        private set

    override fun before() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/") { exchange -> exchange.use { answer(it) } }
            start()
        }
        feed = ReleaseFeed("http://127.0.0.1:${server.address.port}/releases")
    }

    override fun after() = server.stop(0)

    fun publish(version: Int) {
        newestIs("$version\n")
        pages[apk(version)] = "the app $version"
    }

    fun newestIs(text: String) {
        pages["/releases/latest/download/version.txt"] = text
    }

    fun loseFile(version: Int) {
        pages -= apk(version)
    }

    fun breakOff(version: Int) {
        brokenOff = apk(version)
    }

    fun failWith(code: Int?) {
        error = code
    }

    private fun apk(version: Int) = "/releases/download/v$version/questline.apk"

    private fun answer(exchange: HttpExchange) {
        val path = exchange.requestURI.path
        if (path.endsWith(".apk")) downloads++
        val page = pages[path]?.encodeToByteArray()
        val code = error ?: if (page == null) HttpURLConnection.HTTP_NOT_FOUND else HTTP_OK
        if (page == null || code != HTTP_OK) return exchange.sendResponseHeaders(code, -1)
        val promised = if (path == brokenOff) page.size + 1 else page.size
        exchange.sendResponseHeaders(code, promised.toLong())
        exchange.responseBody.write(page)
        exchange.responseBody.flush()
    }

    private companion object {
        const val HTTP_OK = HttpURLConnection.HTTP_OK
    }
}

private fun HttpExchange.use(work: (HttpExchange) -> Unit) = try {
    work(this)
} finally {
    close()
}
