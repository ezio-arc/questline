@file:OptIn(ExperimentalForeignApi::class)

package io.github.ezio4518.questline.core.data

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import io.github.ezio4518.questline.core.testing.InMemorySettingsRepository
import io.github.ezio4518.questline.core.testing.exampleItem
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Instant
import kotlin.uuid.Uuid
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import platform.Foundation.NSFileManager
import platform.Foundation.NSString
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.stringWithContentsOfFile

private const val SCHEMAS = "schemas/io.github.ezio4518.questline.core.data.QuestlineDatabase"
private val NOON = Instant.parse("2026-12-24T12:00:00Z")

private const val FIRST_VERSION = 1
private const val NEWEST_VERSION = 7

/** Opens files as older versions of the app left them. */
class MigrationTest {
    private val folder = "${NSTemporaryDirectory()}questline-${Uuid.random()}"

    @AfterTest
    fun remove() {
        NSFileManager.defaultManager.removeItemAtPath(folder, null)
    }

    @BeforeTest
    fun makeTheFolder() {
        NSFileManager.defaultManager.createDirectoryAtPath(folder, true, null, null)
    }

    private suspend fun open(version: Int, use: suspend (Storage, QuestlineDatabase) -> Unit) {
        val file = "$folder/$version.db"
        create(file, version)
        val database = Room.databaseBuilder<QuestlineDatabase>(file).open()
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

    private fun create(file: String, version: Int) {
        val schema = Json.parseToJsonElement(read("$SCHEMAS/$version.json"))
            .jsonObject.getValue("database").jsonObject
        val connection = BundledSQLiteDriver().open(file)
        try {
            for (entity in schema.getValue("entities").jsonArray.map { it.jsonObject }) {
                val table = entity.text("tableName")
                val indices = entity["indices"]?.jsonArray.orEmpty().map { it.jsonObject }
                (listOf(entity) + indices).forEach {
                    connection.execSQL(it.text("createSql").replace("\${TABLE_NAME}", table))
                }
            }
            schema.getValue("setupQueries").jsonArray
                .forEach { connection.execSQL(it.jsonPrimitive.content) }
            connection.execSQL("PRAGMA user_version = $version")
            connection.execSQL(
                "INSERT INTO task (id, title, notes, deletedAt, tier, rank, pushCount, " +
                    "needsDecision, overdue, untouchedDays, status, source, createdAt, " +
                    "updatedAt) VALUES " +
                    "('a', 'Visa', NULL, NULL, 'SIDE', 'i', 0, 0, 0, 0, 'OPEN', 'APP', 0, 0), " +
                    "('gone', 'Secret', 'x', 1, 'SIDE', 'i', 0, 0, 0, 0, 'OPEN', 'APP', 0, 0)"
            )
        } finally {
            connection.close()
        }
    }

    private fun JsonObject.text(name: String) = getValue(name).jsonPrimitive.content

    private fun read(path: String): String =
        checkNotNull(NSString.stringWithContentsOfFile(path, NSUTF8StringEncoding, null)) { path }
}
