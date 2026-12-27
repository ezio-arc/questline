package io.github.ezio4518.questline.logging

import com.posthog.PostHogEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PostHogAnalyticsTest {
    @Test
    fun anEventOfPostHogItselfIsNotSent() {
        assertNull(PostHogEvent("\$exception", "id", mutableMapOf("message" to "Gym")).onlyOurs())
    }

    @Test
    fun ourEventLosesOnlyWhatNoNumberNeeds() {
        val sent = PostHogEvent(
            event = "task_created",
            distinctId = "id",
            properties = mutableMapOf(
                "tier" to "main",
                "\$os_version" to "16",
                "\$network_carrier" to "Jio",
                "\$timezone" to "Asia/Kolkata"
            )
        ).onlyOurs()

        assertEquals(mapOf("tier" to "main", "\$os_version" to "16"), sent?.properties)
    }
}
