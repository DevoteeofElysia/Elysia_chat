package io.github.devoteeofelysia.companion.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ChatMessageEntity::class,
        SummaryWindowEntity::class,
        SummaryEntity::class,
        FactEntity::class,
        MemoryVectorEntity::class,
        EmotionDiaryEntity::class,
        ProactiveNotificationLogEntity::class,
        ApiUsageEntity::class,
        ReminderEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class ElysiaDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatMessageDao
    abstract fun usageDao(): ApiUsageDao
    abstract fun summaryWindowDao(): SummaryWindowDao
    abstract fun summaryDao(): SummaryDao
    abstract fun factDao(): FactDao
    abstract fun notificationLogDao(): NotificationLogDao
    abstract fun emotionDiaryDao(): EmotionDiaryDao
    abstract fun reminderDao(): ReminderDao
    abstract fun memoryVectorDao(): MemoryVectorDao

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

        fun build(context: Context): ElysiaDatabase =
            Room.databaseBuilder(context, ElysiaDatabase::class.java, NAME)
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
