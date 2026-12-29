package io.github.ezio4518.questline.core.data

import androidx.room3.AutoMigration
import androidx.room3.ColumnTypeConverters
import androidx.room3.ConstructedBy
import androidx.room3.Database
import androidx.room3.RoomDatabase
import androidx.room3.RoomDatabaseConstructor
import androidx.room3.migration.AutoMigrationSpec
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

internal const val DATABASE_NAME = "questline.db"

@Database(
    entities = [
        TaskEntity::class,
        PushEventEntity::class,
        ChecklistItemEntity::class,
        DayStateEntity::class,
        DayRecordEntity::class,
        InboxItemEntity::class,
        SyncBaseEntity::class,
        SyncStateEntity::class
    ],
    version = 7,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5),
        AutoMigration(from = 5, to = 6),
        AutoMigration(from = 6, to = 7, spec = ForgetDeletedTexts::class)
    ]
)
@ColumnTypeConverters(Converters::class)
@ConstructedBy(QuestlineDatabaseConstructor::class)
internal abstract class QuestlineDatabase : RoomDatabase() {
    abstract fun taskDao(): TaskDao

    abstract fun dayDao(): DayDao

    abstract fun inboxDao(): InboxDao

    abstract fun syncDao(): SyncDao

    abstract fun repairDao(): RepairDao

    abstract fun eraseDao(): EraseDao
}

/** Until this version, a deleted task kept what the user had written in it. */
internal class ForgetDeletedTexts : AutoMigrationSpec {
    override suspend fun onPostMigrate(connection: SQLiteConnection) {
        connection.execSQL(
            "UPDATE $TASK SET title = '$DELETED_TITLE', notes = NULL WHERE deletedAt IS NOT NULL"
        )
        connection.execSQL(
            "UPDATE $CHECKLIST_ITEM SET title = '$DELETED_TITLE' WHERE deletedAt IS NOT NULL"
        )
    }
}

// Room writes the actual objects, which the compiler can't see yet when it checks this file.
@Suppress("KotlinNoActualForExpect")
internal expect object QuestlineDatabaseConstructor : RoomDatabaseConstructor<QuestlineDatabase> {
    override fun initialize(): QuestlineDatabase
}

internal fun RoomDatabase.Builder<QuestlineDatabase>.open(): QuestlineDatabase =
    setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()
