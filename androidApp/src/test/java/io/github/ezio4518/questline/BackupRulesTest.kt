package io.github.ezio4518.questline

import io.github.ezio4518.questline.core.analytics.PostHogProject
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

class BackupRulesTest {
    private val perPhone = setOf(
        "notices.xml",
        "questions.xml",
        "updates.xml",
        "panel_life.xml",
        "account.xml",
        "connections.xml",
        "posthog-android-${PostHogProject.TOKEN}.xml",
        "CLARITY_SHARED_PREFERENCES.xml",
        "com.google.firebase.crashlytics.xml",
        "profiling"
    )

    private fun leftOut(text: String): Set<String> =
        Regex("""<exclude domain="(?:sharedpref|file)" path="(.+?)"""")
            .findAll(text).map { it.groupValues[1] }.toSet()

    private fun rules(name: String) = File("src/main/res/xml/$name.xml").readText()

    @Test
    fun whatBelongsToOnePhoneStaysOnIt() {
        val (cloud, transfer) = rules("data_extraction_rules").split("</cloud-backup>")

        assertEquals(perPhone, leftOut(cloud))
        assertEquals(perPhone, leftOut(transfer))
        assertEquals(perPhone, leftOut(rules("backup_rules")))
    }
}
