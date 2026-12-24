package de.zeitplaner.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import de.zeitplaner.app.domain.model.DefaultCategories

@Database(
    entities = [
        CategoryEntity::class,
        TaskEntity::class,
        TaskDependencyEntity::class,
        PlanEntity::class,
        PlanTaskEntity::class,
        TaskStepEntity::class,
        RoutineEntity::class,
        RoutineCheckinEntity::class,
        DocumentEntity::class,
        DocumentPageEntity::class,
        GlucoseReadingEntity::class,
    ],
    version = 4,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun categoryDao(): CategoryDao
    abstract fun taskDao(): TaskDao
    abstract fun dependencyDao(): TaskDependencyDao
    abstract fun planDao(): PlanDao
    abstract fun taskStepDao(): TaskStepDao
    abstract fun routineDao(): RoutineDao
    abstract fun documentDao(): DocumentDao
    abstract fun glucoseReadingDao(): GlucoseReadingDao

    companion object {
        const val NAME = "zeitplaner.db"

        /** Inserts the seven standard categories when the database file is created. */
        val SEED_CALLBACK: Callback = object : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                for (category in DefaultCategories.ALL) {
                    db.execSQL(
                        "INSERT INTO categories (id, name, icon, colorHex, weeklyMinutes, defaultMinutes, isDefault, sortOrder) " +
                            "VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                        arrayOf<Any?>(
                            category.id,
                            category.name,
                            category.icon,
                            category.colorHex,
                            category.weeklyMinutes,
                            category.defaultMinutes,
                            if (category.isDefault) 1 else 0,
                            category.sortOrder,
                        ),
                    )
                }
            }
        }

        /** Adds micro-steps, everyday rhythms with check-ins and the local post/document archive. */
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `task_steps` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`taskId` INTEGER NOT NULL, " +
                        "`title` TEXT NOT NULL, " +
                        "`estimatedMinutes` INTEGER NOT NULL, " +
                        "`sortOrder` INTEGER NOT NULL, " +
                        "`isDone` INTEGER NOT NULL, " +
                        "`doneAt` INTEGER, " +
                        "FOREIGN KEY(`taskId`) REFERENCES `tasks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_task_steps_taskId` ON `task_steps` (`taskId`)")

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `routines` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`daysMask` INTEGER NOT NULL, " +
                        "`startMinute` INTEGER NOT NULL, " +
                        "`durationMinutes` INTEGER NOT NULL, " +
                        "`categoryId` INTEGER, " +
                        "`notes` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`categoryId`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_routines_categoryId` ON `routines` (`categoryId`)")

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `routine_checkins` (" +
                        "`routineId` INTEGER NOT NULL, " +
                        "`epochDay` INTEGER NOT NULL, " +
                        "`completedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`routineId`, `epochDay`), " +
                        "FOREIGN KEY(`routineId`) REFERENCES `routines`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_routine_checkins_epochDay` ON `routine_checkins` (`epochDay`)")

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `documents` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`title` TEXT NOT NULL, " +
                        "`type` TEXT NOT NULL, " +
                        "`sender` TEXT NOT NULL, " +
                        "`recipient` TEXT NOT NULL, " +
                        "`documentDateEpochDay` INTEGER, " +
                        "`dueDateEpochDay` INTEGER, " +
                        "`reference` TEXT NOT NULL, " +
                        "`notes` TEXT NOT NULL, " +
                        "`tags` TEXT NOT NULL, " +
                        "`status` TEXT NOT NULL, " +
                        "`ocrText` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL)",
                )

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `document_pages` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`documentId` INTEGER NOT NULL, " +
                        "`pageIndex` INTEGER NOT NULL, " +
                        "`fileName` TEXT NOT NULL, " +
                        "`width` INTEGER NOT NULL, " +
                        "`height` INTEGER NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`documentId`) REFERENCES `documents`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_document_pages_documentId` ON `document_pages` (`documentId`)")
            }
        }

        /** Adds the local glucose archive; all other data stays unchanged. */
        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `glucose_readings` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`valueMgDl` REAL NOT NULL, " +
                        "`timestamp` INTEGER NOT NULL, " +
                        "`source` TEXT NOT NULL, " +
                        "`externalId` TEXT, " +
                        "`note` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL)",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_glucose_readings_timestamp` ON `glucose_readings` (`timestamp`)")
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_glucose_readings_externalId` " +
                        "ON `glucose_readings` (`externalId`)",
                )
            }
        }

        /**
         * Adds optional reminders to everyday routines. Existing routines keep reminderEnabled=0
         * and all existing data/check-ins stay untouched.
         */
        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `routines` ADD COLUMN `reminderEnabled` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `routines` ADD COLUMN `reminderLeadMinutes` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `routines` ADD COLUMN `channels` INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE `routines` ADD COLUMN `maxEscalation` INTEGER NOT NULL DEFAULT 3")
                db.execSQL("ALTER TABLE `routines` ADD COLUMN `reminderAt` INTEGER")
                db.execSQL("ALTER TABLE `routines` ADD COLUMN `reminderDay` INTEGER")
                db.execSQL("ALTER TABLE `routines` ADD COLUMN `isReminderActive` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `routines` ADD COLUMN `escalationLevel` INTEGER NOT NULL DEFAULT 0")
            }
        }
    }
}
