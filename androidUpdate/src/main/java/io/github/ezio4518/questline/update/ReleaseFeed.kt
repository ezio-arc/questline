package io.github.ezio4518.questline.update

import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

private const val TIMEOUT_MS = 20_000

/**
 * The releases of the app, as `tools/release.sh` publishes them.
 *
 * @param url of the page with all releases.
 */
class ReleaseFeed(private val url: String) {
    /** @throws IOException also when the answer is no version, such as the page of a hotel's Wi-Fi. */
    internal fun newest(): Int = open("$url/latest/download/version.txt") { connection ->
        connection.inputStream.bufferedReader().use { it.readLine() }?.trim()?.toIntOrNull()
    } ?: throw IOException("The answer is no version")

    /** [target] is there only when all of it is. */
    internal fun download(version: Int, target: File) {
        val part = File(target.path + ".part")
        open("$url/download/v$version/questline.apk") { connection ->
            val size = connection.contentLengthLong
            connection.inputStream.use { from -> part.outputStream().use(from::copyTo) }
            if (size >= 0 && part.length() != size) throw IOException("The download broke off")
        }
        if (!part.renameTo(target)) throw IOException("The download can't be kept")
    }

    private fun <T> open(address: String, read: (HttpURLConnection) -> T): T {
        val connection = URL(address).openConnection() as HttpURLConnection
        connection.connectTimeout = TIMEOUT_MS
        connection.readTimeout = TIMEOUT_MS
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                throw IOException("The server answered ${connection.responseCode}")
            }
            return read(connection)
        } finally {
            connection.disconnect()
        }
    }
}
