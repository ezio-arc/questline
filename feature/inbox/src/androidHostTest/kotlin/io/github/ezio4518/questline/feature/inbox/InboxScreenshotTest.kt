package io.github.ezio4518.questline.feature.inbox

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.github.ezio4518.questline.core.model.InboxItemId
import io.github.ezio4518.questline.core.model.InboxSource
import io.github.ezio4518.questline.feature.components.theme.QuestlineTheme
import org.junit.Rule
import org.junit.Test

class InboxScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = PHONE)

    private val issue = InboxRowState(
        id = InboxItemId("a"),
        source = InboxSource.JIRA,
        key = "PLAT-12",
        title = "The export forgets the notes of a task",
        url = "https://acme.atlassian.net/browse/PLAT-12",
        tags = listOf("Bug", "In Progress", "High")
    )
    private val full = InboxState(
        items = listOf(
            issue,
            InboxRowState(
                id = InboxItemId("b"),
                source = InboxSource.GITHUB,
                key = "#48",
                title = "Draw the handle again after the phone was turned, " +
                    "also when the keyboard is open and the panel is on the left side of the screen",
                url = "https://github.com/acme/app/pull/48",
                tags = listOf("app", "Review")
            )
        ),
        isConnected = true
    )

    private fun shoot(inbox: InboxState, dark: Boolean = true) = paparazzi.snapshot {
        QuestlineTheme(dark = dark) { InboxScreen(inbox, InboxActions()) }
    }

    @Test
    fun full() = shoot(full)

    @Test
    fun lightWithADismissedItemAndAnEndedLogin() = shoot(
        full.copy(
            needCare = listOf(InboxSource.GITHUB),
            dismissed = issue.copy(title = "An old idea that nobody wants to follow any more")
        ),
        dark = false
    )

    @Test
    fun largestFont() {
        paparazzi.unsafeUpdateConfig(PHONE.copy(screenHeight = 3400, fontScale = 2f))
        shoot(full)
    }

    @Test
    fun empty() = shoot(InboxState(emptyList(), isConnected = true))

    @Test
    fun notConnected() = shoot(InboxState(emptyList()))

    private companion object {
        val PHONE = DeviceConfig.PIXEL_6A
    }
}
