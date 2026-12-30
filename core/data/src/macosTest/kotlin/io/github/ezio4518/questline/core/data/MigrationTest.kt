package io.github.ezio4518.questline.core.data

import androidx.sqlite.execSQL
import io.github.ezio4518.questline.core.model.Area
import io.github.ezio4518.questline.core.testing.InMemorySettingsRepository
import io.github.ezio4518.questline.core.testing.exampleItem
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

private val NOON = Instant.parse("2026-12-24T12:00:00Z")

private const val FIRST_VERSION = 1
private const val FIRST_WITH_SYNC = 4
private const val NEWEST_VERSION = 7

/** Opens files as older versions of the app left them. */
class MigrationTest {
    private val files = OlderFiles()

    @AfterTest
    fun remove() = files.remove()

    private suspend fun open(
        version: Int,
        areaOnServer: String? = null,
        use: suspend (Storage, QuestlineDatabase) -> Unit
    ) {
        val name = "$version-$areaOnServer"
        create(name, version, areaOnServer)
        val database = files.open(name)
        try {
            use(Storage(database, InMemorySettingsRepository()), database)
        } finally {
            database.close()
        }
    }

    @Test
    fun theTasksOfEveryOlderVersionAreThereAndTheInboxWorks() = runTest {
        for (version in FIRST_VERSION..<NEWEST_VERSION) {
            open(version) { storage, _ ->
                assertEquals(listOf("Visa"), storage.allTasks().map { it.title }, "from $version")
                storage.inbox.found(listOf(exampleItem(1)), NOON)
                assertEquals(listOf(exampleItem(1)), storage.inbox.waiting.first())
            }
        }
    }

    /** Older versions kept its text. */
    @Test
    fun aTaskThatWasDeletedBeforeTheUpdateHasNoTextAfterIt() = runTest {
        open(NEWEST_VERSION - 1) { _, database ->
            val deleted = assertNotNull(database.taskDao().anyTask("gone"))
            assertEquals(DELETED_TITLE, deleted.title)
            assertNull(deleted.notes)
        }
    }

    /** It came in while this device had no place for it. */
    @Test
    fun anAreaThatOnlyTheLastSyncKnowsIsOnTheTaskAfterTheUpdate() = runTest {
        for (version in FIRST_WITH_SYNC..<NEWEST_VERSION) {
            open(version, areaOnServer = "\"WORK\"") { storage, _ ->
                assertEquals(Area.WORK, storage.allTasks().single().area, "from $version")
            }
        }
    }

    @Test
    fun aTaskWithNoAreaOrAnUnknownOneCanStillBeReadAfterTheUpdate() = runTest {
        for (area in listOf("null", "\"HOBBY\"")) {
            open(NEWEST_VERSION - 1, areaOnServer = area) { storage, _ ->
                assertNull(storage.allTasks().single().area)
            }
        }
    }

    /** @param areaOnServer as JSON. */
    private fun create(name: String, version: Int, areaOnServer: String?) =
        files.create(name, version) { connection ->
            connection.execSQL(
                "INSERT INTO task (id, title, notes, deletedAt, tier, rank, pushCount, " +
                    "needsDecision, overdue, untouchedDays, status, source, createdAt, " +
                    "updatedAt) VALUES " +
                    "('a', 'Visa', NULL, NULL, 'SIDE', 'i', 0, 0, 0, 0, 'OPEN', 'APP', 0, 0), " +
                    "('gone', 'Secret', 'x', 1, 'SIDE', 'i', 0, 0, 0, 0, 'OPEN', 'APP', 0, 0)"
            )
            if (areaOnServer != null) {
                connection.execSQL(
                    "INSERT INTO sync_base (kind, id, body) " +
                        "VALUES ('$TASK', 'a', '{\"area\":$areaOnServer}')"
                )
            }
        }
}
