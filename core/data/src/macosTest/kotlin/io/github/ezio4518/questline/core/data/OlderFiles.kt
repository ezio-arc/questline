@file:OptIn(ExperimentalForeignApi::class)

package io.github.ezio4518.questline.core.data

import androidx.room3.Room
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlin.uuid.Uuid
import kotlinx.cinterop.ExperimentalForeignApi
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

/** A folder with database files as older versions of the app left them. */
internal class OlderFiles {
    private val folder = "${NSTemporaryDirectory()}questline-${Uuid.random()}"

    init {
        NSFileManager.defaultManager.createDirectoryAtPath(folder, true, null, null)
    }

    fun remove() {
        NSFileManager.defaultManager.removeItemAtPath(folder, null)
    }

    fun path(name: String) = "$folder/$name.db"

    fun open(name: String): QuestlineDatabase =
        Room.databaseBuilder<QuestlineDatabase>(path(name)).open()

    /** Makes the tables of [version], and [fill] puts something in them. */
    fun create(name: String, version: Int, fill: (SQLiteConnection) -> Unit) {
        val connection = BundledSQLiteDriver().open(path(name))
        try {
            for (entity in entities(version)) {
                val table = entity.text("tableName")
                val indices = entity["indices"]?.jsonArray.orEmpty().map { it.jsonObject }
                (listOf(entity) + indices).forEach {
                    connection.execSQL(it.text("createSql").replace("\${TABLE_NAME}", table))
                }
            }
            schema(version).getValue("setupQueries").jsonArray
                .forEach { connection.execSQL(it.jsonPrimitive.content) }
            connection.execSQL("PRAGMA user_version = $version")
            fill(connection)
        } finally {
            connection.close()
        }
    }

    /** Makes the file [name] of [version] with all of the newer file [from] that has a place in it. */
    fun copyBack(from: String, name: String, version: Int, change: (SQLiteConnection) -> Unit) =
        create(name, version) { connection ->
            connection.execSQL("ATTACH DATABASE '${path(from)}' AS newer")
            for (entity in entities(version)) {
                val table = entity.text("tableName")
                val fields = entity.getValue("fields").jsonArray.map { it.jsonObject }
                val columns = fields.joinToString { "`${it.text("columnName")}`" }
                connection.execSQL(
                    "INSERT INTO $table ($columns) SELECT $columns FROM newer.$table"
                )
            }
            connection.execSQL("DETACH DATABASE newer")
            change(connection)
        }

    private fun entities(version: Int) =
        schema(version).getValue("entities").jsonArray.map { it.jsonObject }

    private fun schema(version: Int): JsonObject =
        Json.parseToJsonElement(read("$SCHEMAS/$version.json"))
            .jsonObject.getValue("database").jsonObject

    private fun JsonObject.text(name: String) = getValue(name).jsonPrimitive.content

    private fun read(path: String): String =
        checkNotNull(NSString.stringWithContentsOfFile(path, NSUTF8StringEncoding, null)) { path }
}
