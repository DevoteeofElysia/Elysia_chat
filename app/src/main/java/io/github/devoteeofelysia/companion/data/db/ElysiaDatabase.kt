package io.github.devoteeofelysia.companion.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ChatSessionEntity::class,
        ChatMessageEntity::class,
        SummaryWindowEntity::class,
        SummaryEntity::class,
        FactEntity::class,
        MemoryVectorEntity::class,
        EmotionDiaryEntity::class,
        ProactiveNotificationLogEntity::class,
        ApiUsageEntity::class,
        ReminderEntity::class,
        DdlEntity::class,
        CourseEntity::class,
        FlashcardEntity::class,
        ExpenseEntity::class,
        CourseGradeEntity::class,
        ElysiaLetterEntity::class,
        SpecialDayEntity::class,
    ],
    version = 9,
    exportSchema = true,
)
abstract class ElysiaDatabase : RoomDatabase() {
    abstract fun sessionDao(): ChatSessionDao
    abstract fun chatDao(): ChatMessageDao
    abstract fun usageDao(): ApiUsageDao
    abstract fun summaryWindowDao(): SummaryWindowDao
    abstract fun summaryDao(): SummaryDao
    abstract fun factDao(): FactDao
    abstract fun notificationLogDao(): NotificationLogDao
    abstract fun emotionDiaryDao(): EmotionDiaryDao
    abstract fun reminderDao(): ReminderDao
    abstract fun memoryVectorDao(): MemoryVectorDao
    abstract fun ddlDao(): DdlDao
    abstract fun courseDao(): CourseDao
    abstract fun flashcardDao(): FlashcardDao
    abstract fun expenseDao(): ExpenseDao
    abstract fun courseGradeDao(): CourseGradeDao
    abstract fun letterDao(): ElysiaLetterDao
    abstract fun specialDayDao(): SpecialDayDao

    companion object {
        private const val NAME = "elysia.db"

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `reminder` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`title` TEXT NOT NULL, " +
                        "`repeat_type` TEXT NOT NULL, " +
                        "`weekdays` TEXT NOT NULL, " +
                        "`times` TEXT NOT NULL, " +
                        "`once_date` TEXT, " +
                        "`notify` INTEGER NOT NULL, " +
                        "`ring` INTEGER NOT NULL, " +
                        "`enabled` INTEGER NOT NULL, " +
                        "`last_fired_at` INTEGER, " +
                        "`created_at` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_reminder_enabled` ON `reminder` (`enabled`)")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `chat_session` (" +
                        "`id` TEXT NOT NULL, " +
                        "`title` TEXT NOT NULL, " +
                        "`created_at` INTEGER NOT NULL, " +
                        "`updated_at` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`id`))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_chat_session_updated_at` ON `chat_session` (`updated_at`)")
                db.execSQL(
                    "ALTER TABLE `chat_message` ADD COLUMN `session_id` TEXT NOT NULL DEFAULT 'default'"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_chat_message_session_id` ON `chat_message` (`session_id`)")
                val now = System.currentTimeMillis()
                db.execSQL(
                    "INSERT OR IGNORE INTO `chat_session` (`id`, `title`, `created_at`, `updated_at`) " +
                        "VALUES ('default', '最初的邂逅 ♪', $now, $now)"
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `ddl_item` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`title` TEXT NOT NULL, " +
                        "`course` TEXT NOT NULL, " +
                        "`due_at` INTEGER NOT NULL, " +
                        "`done` INTEGER NOT NULL, " +
                        "`calendar_event_id` INTEGER, " +
                        "`source` TEXT NOT NULL, " +
                        "`reminded_24h` INTEGER NOT NULL, " +
                        "`reminded_3h` INTEGER NOT NULL, " +
                        "`created_at` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ddl_item_due_at` ON `ddl_item` (`due_at`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ddl_item_done` ON `ddl_item` (`done`)")

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `course_slot` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`location` TEXT NOT NULL, " +
                        "`day_of_week` INTEGER NOT NULL, " +
                        "`start_period` INTEGER NOT NULL, " +
                        "`end_period` INTEGER NOT NULL, " +
                        "`start_hour` INTEGER NOT NULL, " +
                        "`start_minute` INTEGER NOT NULL, " +
                        "`end_hour` INTEGER NOT NULL, " +
                        "`end_minute` INTEGER NOT NULL, " +
                        "`week_parity` INTEGER NOT NULL, " +
                        "`color_index` INTEGER NOT NULL, " +
                        "`created_at` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_course_slot_day_of_week` ON `course_slot` (`day_of_week`)")

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `flashcard` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`front` TEXT NOT NULL, " +
                        "`back` TEXT NOT NULL, " +
                        "`tag` TEXT NOT NULL, " +
                        "`next_review_at` INTEGER NOT NULL, " +
                        "`interval_days` INTEGER NOT NULL, " +
                        "`created_at` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_flashcard_next_review_at` ON `flashcard` (`next_review_at`)")
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `ddl_item` ADD COLUMN `ring_at_due` INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `ddl_item` ADD COLUMN `alert_mode` INTEGER NOT NULL DEFAULT 2")
                db.execSQL("UPDATE `ddl_item` SET `alert_mode` = 3 WHERE `ring_at_due` = 1")
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `expense_record` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`amount` REAL NOT NULL, " +
                        "`category` TEXT NOT NULL, " +
                        "`note` TEXT NOT NULL, " +
                        "`month_key` TEXT NOT NULL, " +
                        "`created_at` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_expense_record_month_key` ON `expense_record` (`month_key`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_expense_record_created_at` ON `expense_record` (`created_at`)")
            }
        }

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `course_grade` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`credits` REAL NOT NULL, " +
                        "`score` REAL NOT NULL, " +
                        "`semester` TEXT NOT NULL, " +
                        "`is_estimated` INTEGER NOT NULL, " +
                        "`created_at` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_course_grade_semester` ON `course_grade` (`semester`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_course_grade_created_at` ON `course_grade` (`created_at`)")
            }
        }

        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `elysia_letter` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`kind` TEXT NOT NULL, " +
                        "`title` TEXT NOT NULL, " +
                        "`user_content` TEXT NOT NULL, " +
                        "`elysia_reply` TEXT NOT NULL, " +
                        "`mood_tag` TEXT NOT NULL, " +
                        "`unlock_at` INTEGER NOT NULL, " +
                        "`opened` INTEGER NOT NULL, " +
                        "`opened_at` INTEGER, " +
                        "`created_at` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_elysia_letter_unlock_at` ON `elysia_letter` (`unlock_at`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_elysia_letter_created_at` ON `elysia_letter` (`created_at`)")

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `special_day` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`title` TEXT NOT NULL, " +
                        "`date_iso` TEXT NOT NULL, " +
                        "`repeat_yearly` INTEGER NOT NULL, " +
                        "`icon_tag` TEXT NOT NULL, " +
                        "`note` TEXT NOT NULL, " +
                        "`remind_enabled` INTEGER NOT NULL, " +
                        "`is_builtin` INTEGER NOT NULL, " +
                        "`created_at` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_special_day_date_iso` ON `special_day` (`date_iso`)")
            }
        }

        fun build(context: Context): ElysiaDatabase =
            Room.databaseBuilder(context, ElysiaDatabase::class.java, NAME)
                .addMigrations(
                    MIGRATION_1_2,
                    MIGRATION_2_3,
                    MIGRATION_3_4,
                    MIGRATION_4_5,
                    MIGRATION_5_6,
                    MIGRATION_6_7,
                    MIGRATION_7_8,
                    MIGRATION_8_9,
                )
                .build()
    }
}
