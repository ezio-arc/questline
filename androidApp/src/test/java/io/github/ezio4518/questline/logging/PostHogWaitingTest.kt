package io.github.ezio4518.questline.logging

import com.posthog.PostHog
import com.posthog.PostHogConfig
import com.posthog.PostHogInternal
import com.posthog.internal.PostHogNetworkStatus
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val WAIT_SECONDS = 10L
private const val EVENT = "task_"

/** With the real PostHog, because an update of it can store the events in another way. */
@OptIn(PostHogInternal::class)
class PostHogWaitingTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val server = ServerSocket(0, 0, InetAddress.getLoopbackAddress())
    private val received = LinkedBlockingQueue<String>()

    @Volatile
    private var isOnline = false

    private val client = PostHogClient(waiting = { folder.root }) {
        PostHog.with(
            PostHogConfig("token", "http://localhost:${server.localPort}").apply {
                storagePrefix = folder.root.path
                flushAt = 1
                preloadFeatureFlags = false
                networkStatus = object : PostHogNetworkStatus {
                    override fun isConnected() = isOnline
                }
            }
        )
    }

    @After
    fun close() = server.close()

    @Test
    fun whatIsDeletedIsNeverSentAndWhatComesLaterIs() = runBlocking {
        thread(isDaemon = true) { while (!server.isClosed) answerOne() }
        client.use { capture("${EVENT}created") }
        waitUntil { waiting().isNotEmpty() }

        client.deleteWaiting()
        assertEquals(emptyList<File>(), waiting())

        isOnline = true
        client.use { capture("${EVENT}pushed") }
        val sent = received.poll(WAIT_SECONDS, TimeUnit.SECONDS).orEmpty()
        assertTrue(sent, "${EVENT}pushed" in sent)
        assertFalse(sent, "${EVENT}created" in sent)
    }

    private fun waiting(): List<File> = folder.root.walk().filter { it.isFile }.toList()

    private fun waitUntil(isTrue: () -> Boolean) {
        val end = System.nanoTime() + TimeUnit.SECONDS.toNanos(WAIT_SECONDS)
        while (!isTrue()) check(System.nanoTime() < end) { "Nothing came" }
    }

    private fun answerOne() = runCatching {
        server.accept().use { socket ->
            val message = socket.getInputStream().readMessage()
            if (EVENT in message) received += message
            val answer =
                listOf("HTTP/1.1 200 OK", "Content-Length: 2", "Connection: close", "", "{}")
            socket.getOutputStream().write(answer.joinToString("\r\n").toByteArray())
        }
    }
}

private fun InputStream.readMessage(): String {
    val input = BufferedInputStream(this)
    val head = generateSequence { input.readLine() }.takeWhile { it.isNotEmpty() }.toList()
    val size = head.find { it.startsWith("content-length:", ignoreCase = true) }
        ?.substringAfter(":")?.trim()?.toInt() ?: 0
    val body = ByteArray(size).also { bytes ->
        var read = 0
        while (read < size) read += input.read(bytes, read, size - read)
    }
    val isZipped = head.any { it.equals("content-encoding: gzip", ignoreCase = true) }
    return (if (isZipped) GZIPInputStream(body.inputStream()) else body.inputStream())
        .use { it.readBytes().decodeToString() }
}

private fun InputStream.readLine(): String {
    val line = StringBuilder()
    while (true) {
        val next = read()
        if (next == -1 || next == '\n'.code) return line.toString().trimEnd()
        line.append(next.toChar())
    }
}
