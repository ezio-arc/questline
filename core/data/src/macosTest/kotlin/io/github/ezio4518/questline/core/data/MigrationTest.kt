@file:OptIn(ExperimentalForeignApi::class)

package io.github.ezio4518.questline.core.data

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import io.github.ezio4518.questline.core.testing.InMemorySettingsRepository
import io.github.ezio4518.questline.core.testing.exampleItem
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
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

/** Opens files as older versions of the app left them. */
class MigrationTest {
    private val folder = "${NSTemporaryDirectory()}questline-${Uuid.random()}"

    @AfterTest
    fun remove() {
        NSFileManager.defaultManager.removeItemAtPath(folder, null)
    }

    @Test
    fun theTasksOfVersion5AreThereAndTheInboxWorks() = runTest {
        NSFileManager.defaultManager.createDirectoryAtPath(folder, true, null, null)
        val file = "$folder/$DATABASE_NAME"
        create(file, version = 5)

        val database = Room.databaseBuilder<QuestlineDatabase>(file).open()
        try {
            val storage = Storage(database, InMemorySettingsRepository())
            assertEquals(listOf("Visa"), storage.allTasks().map { it.title })
            storage.inbox.found(listOf(exampleItem(1)), NOON)
            assertEquals(listOf(exampleItem(1)), storage.inbox.waiting.first())
        } finally {
            database.close()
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
                "INSERT INTO task (id, title, tier, rank, pushCount, needsDecision, overdue, " +
                    "untouchedDays, status, source, createdAt, updatedAt) " +
                    "VALUES ('a', 'Visa', 'SIDE', 'i', 0, 0, 0, 0, 'OPEN', 'APP', 0, 0)"
            )
        } finally {
            connection.close()
        }
    }

    private fun JsonObject.text(name: String) = getValue(name).jsonPrimitive.content

    private fun read(path: String): String =
        checkNotNull(NSString.stringWithContentsOfFile(path, NSUTF8StringEncoding, null)) { path }
}
