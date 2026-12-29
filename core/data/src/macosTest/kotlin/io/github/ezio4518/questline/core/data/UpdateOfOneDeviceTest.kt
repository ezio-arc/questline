package io.github.ezio4518.questline.core.data

import androidx.sqlite.execSQL
import io.github.ezio4518.questline.core.model.Area
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.sync.SyncOutcome
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.test.runTest

private const val BEFORE_AREAS = 4
private const val FIRST_WITH_AREAS = 5
private const val BEFORE_THIS_ONE = 6

/** A Mac gets this version of the app later than the phone beside it. */
internal class UpdateOfOneDeviceTest : SyncedPhones() {
    private val files = OlderFiles()

    @AfterTest
    fun remove() = files.remove()

    /** The file of a Mac that synced with an app of [version], and got no areas from it. */
    private suspend fun macFrom(version: Int): Phone {
        val now = files.open("now $version")
        Phone(now).synced()
        now.close()
        files.copyBack("now $version", "then $version", version) {
            if (version >= FIRST_WITH_AREAS) it.execSQL("UPDATE $TASK SET area = NULL")
        }
        return Phone(files.open("then $version"))
    }

    @Test
    fun theAreasOfTheOtherDeviceStay() = runTest {
        for (version in BEFORE_AREAS..BEFORE_THIS_ONE) {
            val phone = Phone()
            val id = phone.addWork("Visa $version")
            phone.synced()

            val mac = macFrom(version)
            assertEquals(SyncOutcome.Done(received = 0, sent = 0), mac.sync(), "from $version")
            phone.synced()

            for (device in listOf(mac, phone)) {
                assertEquals(Area.WORK, device.task(id).area, "from $version")
            }
        }
    }

    private suspend fun Phone.addWork(title: String): TaskId {
        val id = add(title)
        edit(id, MORNING + 1.hours) { it.copy(area = Area.WORK) }
        return id
    }
}
