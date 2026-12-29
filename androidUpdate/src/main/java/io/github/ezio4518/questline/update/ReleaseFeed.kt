package io.github.ezio4518.questline.update

import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

private const val TIMEOUT_MS = 20_000

/** The server answered, but with something else than a release. */
internal class BadAnswer(val code: Int) : IOException("The server answered $code") {
    /** The release itself is wrong, so another try gets the same answer. */
    val isFinal: Boolean
        get() = code == HttpURLConnection.HTTP_OK || code == HttpURLConnection.HTTP_NOT_FOUND
}

/**
 * The releases of the app, as `tools/release.sh` publishes them.
 *
 * @param url of the page with all releases.
 */
class ReleaseFeed(private val url: String) {
    /** @throws IOException also when the answer is no version, such as the page of a hotel's Wi-Fi. */
    internal fun newest(): Int = open("$url/latest/download/version.txt") { connection ->
        connection.inputStream.bufferedReader().use { it.readLine() }?.trim()?.toIntOrNull()
    } ?: throw BadAnswer(HttpURLConnection.HTTP_OK)

    /** [target] is there only when all of it is. */
    internal fun download(version: Int, target: File) {
        val part = File(target.path + ".part")
        try {
            open("$url/download/v$version/questline.apk") { connection ->
                // Throws when less comes than the server promised.
                connection.inputStream.use { from -> part.outputStream().use(from::copyTo) }
            }
            if (!part.renameTo(target)) throw IOException("The download can't be kept")
        } finally {
            part.delete()
        }
    }

    private fun <T> open(address: String, read: (HttpURLConnection) -> T): T {
        val connection = URL(address).openConnection() as HttpURLConnection
        connection.connectTimeout = TIMEOUT_MS
        connection.readTimeout = TIMEOUT_MS
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                throw BadAnswer(connection.responseCode)
            }
            return read(connection)
        } finally {
            connection.disconnect()
        }
    }
}
