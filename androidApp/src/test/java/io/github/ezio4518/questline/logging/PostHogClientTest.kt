package io.github.ezio4518.questline.logging

import com.posthog.PostHogEvent
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class PostHogClientTest {
    @Test
    fun anEventThatIsNotOursIsNotSent() {
        for (name in listOf("\$exception", "Application Opened", "survey shown")) {
            assertNull(PostHogEvent(name, "id", mutableMapOf("message" to "Gym")).onlyOurs())
        }
    }

    @Test
    fun ourEventKeepsOnlyWhatTheDocsTell() {
        val sent = PostHogEvent(
            event = "task_created",
            distinctId = "id",
            properties = mutableMapOf(
                "tier" to "main",
                "\$os_version" to "16",
                "\$network_carrier" to "Jio",
                "\$is_sideloaded" to true,
                "\$session_id" to "visit",
                "\$added_by_an_update" to "Gym"
            )
        ).onlyOurs()

        assertEquals(mapOf("tier" to "main", "\$os_version" to "16"), sent?.properties)
    }

    @Test
    fun postHogCapturesNothingByItselfAndAsksUsBeforeItSends() {
        val config = postHogConfig(File("waiting"))

        assertEquals("waiting", config.storagePrefix)
        assertFalse(config.captureApplicationLifecycleEvents)
        assertFalse(config.captureDeepLinks)
        assertFalse(config.captureScreenViews)
        assertFalse(config.sessionReplay)
        assertFalse(config.sessionReplayConfig.captureLogcat)
        assertFalse(config.errorTrackingConfig.autoCapture)
        val event = PostHogEvent("\$exception", "id", mutableMapOf("message" to "Gym"))
        assertNull(config.beforeSendList.single().run(event))
    }

    @Test
    fun itStartsOnceAndKeepsTheOrder() = runTest {
        var starts = 0
        val client = PostHogClient(waiting = { File("none") }) {
            starts++
            fakePostHog { _, _ -> null }
        }
        val order = mutableListOf<Int>()

        val app = CoroutineScope(Dispatchers.Default)
        val calls = List(50) { number ->
            app.launch(start = CoroutineStart.UNDISPATCHED) { client.use { order += number } }
        }
        calls.forEach { it.join() }

        assertEquals(1, starts)
        assertEquals(List(50) { it }, order)
    }
}
