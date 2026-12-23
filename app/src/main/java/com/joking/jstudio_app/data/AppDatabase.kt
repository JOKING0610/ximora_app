package com.joking.jstudio_app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        SessionEntity::class,
        MessageEntity::class,
        MemoryEntity::class,
        MemorySummaryEntity::class,
        TraceEntity::class,
        TaskEntity::class,
        TaskRunEntity::class,
        ScreenSkillEntity::class,
    ],
    version = 22,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun sessionDao(): SessionDao
    abstract fun messageDao(): MessageDao
    abstract fun memoryDao(): MemoryDao
    abstract fun memorySummaryDao(): MemorySummaryDao
    abstract fun traceDao(): TraceDao
    abstract fun taskDao(): TaskDao
    abstract fun taskRunDao(): TaskRunDao
    abstract fun screenSkillDao(): ScreenSkillDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE messages ADD COLUMN attachments TEXT DEFAULT NULL")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `memories` (`id` TEXT NOT NULL, `content` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `memory_summary` (`id` TEXT NOT NULL, `content` TEXT NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL, `consolidatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                )
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `book_sources` (`id` TEXT NOT NULL, `bookSourceUrl` TEXT NOT NULL, " +
                        "`bookSourceName` TEXT NOT NULL, `bookSourceGroup` TEXT NOT NULL, `enabled` INTEGER NOT NULL, " +
                        "`builtin` INTEGER NOT NULL, `raw` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`id`))",
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_book_sources_bookSourceUrl` ON `book_sources` (`bookSourceUrl`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `novels` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `author` TEXT NOT NULL, " +
                        "`sourceName` TEXT NOT NULL, `bookUrl` TEXT NOT NULL, `totalChapters` INTEGER NOT NULL, " +
                        "`doneChapters` INTEGER NOT NULL, `status` TEXT NOT NULL, `fileName` TEXT, `fileUri` TEXT, " +
                        "`filePath` TEXT, `sizeKb` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`id`))",
                )
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS `book_sources`")
                db.execSQL("DROP TABLE IF EXISTS `novels`")
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE messages ADD COLUMN timeline TEXT DEFAULT NULL")
            }
        }

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `traces` (`traceId` TEXT NOT NULL, `sessionId` TEXT NOT NULL, " +
                        "`startedAt` INTEGER NOT NULL, `endedAt` INTEGER NOT NULL, `status` TEXT NOT NULL, " +
                        "`steps` INTEGER NOT NULL, `eventsJson` TEXT NOT NULL, PRIMARY KEY(`traceId`))",
                )
            }
        }

        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `tasks` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, " +
                        "`goal` TEXT NOT NULL, `status` TEXT NOT NULL, `plan` TEXT NOT NULL, " +
                        "`currentStep` INTEGER NOT NULL, `artifacts` TEXT NOT NULL, `log` TEXT NOT NULL, " +
                        "`sessionId` TEXT, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                        "`deadline` INTEGER, `triggerSpec` TEXT, PRIMARY KEY(`id`))",
                )
            }
        }

        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tasks ADD COLUMN lastTriggerAt INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `templates` (`id` TEXT NOT NULL, `taskTitle` TEXT NOT NULL, " +
                        "`goal` TEXT NOT NULL, `stepsJson` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`id`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `lessons` (`id` TEXT NOT NULL, `taskTitle` TEXT NOT NULL, " +
                        "`reason` TEXT NOT NULL, `at` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                )
            }
        }

        private val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `action_experiences` (`id` TEXT NOT NULL, " +
                        "`taskPattern` TEXT NOT NULL, `actionsJson` TEXT NOT NULL, " +
                        "`success` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                )
            }
        }

        private val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS `action_experiences`")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `screen_skills` (`id` TEXT NOT NULL, " +
                        "`appLabel` TEXT NOT NULL, `packageName` TEXT, `goal` TEXT NOT NULL, " +
                        "`stepsJson` TEXT NOT NULL, `useCount` INTEGER NOT NULL DEFAULT 0, " +
                        "`lastUsedAt` INTEGER NOT NULL DEFAULT 0, `createdAt` INTEGER NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                )
            }
        }

        private val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sessions ADD COLUMN mode TEXT NOT NULL DEFAULT 'agent'")
            }
        }

        private val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sessions ADD COLUMN workspacePath TEXT DEFAULT NULL")
            }
        }

        private val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sessions ADD COLUMN pinned INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_16_17 = object : Migration(16, 17) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS `tasks`")
                db.execSQL("DROP TABLE IF EXISTS `templates`")
                db.execSQL("DROP TABLE IF EXISTS `lessons`")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `tasks` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, " +
                        "`prompt` TEXT NOT NULL, `schedule` TEXT NOT NULL, `sessionId` TEXT, " +
                        "`enabled` INTEGER NOT NULL, `nextFireAt` INTEGER NOT NULL, " +
                        "`lastFiredAt` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `task_runs` (`id` TEXT NOT NULL, `taskId` TEXT NOT NULL, " +
                        "`firedAt` INTEGER NOT NULL, `status` TEXT NOT NULL, `sessionId` TEXT, " +
                        "`note` TEXT NOT NULL, `manual` INTEGER NOT NULL, PRIMARY KEY(`id`), " +
                        "FOREIGN KEY(`taskId`) REFERENCES `tasks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_task_runs_taskId` ON `task_runs` (`taskId`)")
            }
        }

        private val MIGRATION_17_18 = object : Migration(17, 18) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE messages ADD COLUMN summaryMeta TEXT DEFAULT NULL")
            }
        }

        private val MIGRATION_18_19 = object : Migration(18, 19) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE messages ADD COLUMN skills TEXT DEFAULT NULL")
            }
        }

        private val MIGRATION_20_21 = object : Migration(20, 21) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE messages ADD COLUMN usage TEXT DEFAULT NULL")
            }
        }

        fun getInstance(context: Context): AppDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "xingmeng.db",
                )
                    .addMigrations(
                        MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4,
                        MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8,
                        MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12,
                        MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16,
                        MIGRATION_16_17, MIGRATION_17_18, MIGRATION_18_19,
                        MIGRATION_20_21,
                    )
                    .build().also { INSTANCE = it }
            }
    }
}
