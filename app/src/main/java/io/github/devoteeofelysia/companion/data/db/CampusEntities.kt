package io.github.devoteeofelysia.companion.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** 大学生 DDL 死线任务（支持与手机自带系统日历双向协同）。 */
@Entity(
    tableName = "ddl_item",
    indices = [Index("due_at"), Index("done")],
)
data class DdlEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val course: String = "",
    @ColumnInfo(name = "due_at") val dueAt: Long,
    val done: Boolean = false,
    @ColumnInfo(name = "calendar_event_id") val calendarEventId: Long? = null,
    /** manual / calendar */
    val source: String = "manual",
    @ColumnInfo(name = "reminded_24h") val reminded24h: Boolean = false,
    @ColumnInfo(name = "reminded_3h") val reminded3h: Boolean = false,
    @ColumnInfo(name = "ring_at_due", defaultValue = "0") val ringAtDue: Boolean = false,
    /** 0=关闭, 1=静默通知, 2=震动横幅, 3=到点响铃 */
    @ColumnInfo(name = "alert_mode", defaultValue = "2") val alertMode: Int = 2,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
)

/** 周课表节次项（7×10 水晶矩阵网格）。 */
@Entity(
    tableName = "course_slot",
    indices = [Index("day_of_week")],
)
data class CourseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val location: String = "",
    /** 1 = 周一 .. 7 = 周日 */
    @ColumnInfo(name = "day_of_week") val dayOfWeek: Int,
    /** 1..10 节 */
    @ColumnInfo(name = "start_period") val startPeriod: Int,
    @ColumnInfo(name = "end_period") val endPeriod: Int,
    @ColumnInfo(name = "start_hour") val startHour: Int,
    @ColumnInfo(name = "start_minute") val startMinute: Int,
    @ColumnInfo(name = "end_hour") val endHour: Int,
    @ColumnInfo(name = "end_minute") val endMinute: Int,
    /** 0=每周, 1=单周, 2=双周 */
    @ColumnInfo(name = "week_parity") val weekParity: Int = 0,
    /** 0=樱粉, 1=薰衣草, 2=晴空蓝, 3=薄荷青, 4=蜜桃橘 */
    @ColumnInfo(name = "color_index") val colorIndex: Int = 0,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
)

/** 拍题/聊天的复习闪卡（v1.6 收集，v1.7 接通爱莉抽背）。 */
@Entity(
    tableName = "flashcard",
    indices = [Index("next_review_at")],
)
data class FlashcardEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val front: String,
    val back: String,
    val tag: String = "复习卡",
    @ColumnInfo(name = "next_review_at") val nextReviewAt: Long,
    @ColumnInfo(name = "interval_days") val intervalDays: Int = 1,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
)

/** 聊天式极简记账记录（按月汇总、自动算日均余粮）。 */
@Entity(
    tableName = "expense_record",
    indices = [Index("month_key"), Index("created_at")],
)
data class ExpenseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val amount: Double,
    val category: String,
    val note: String,
    /** yyyy-MM */
    @ColumnInfo(name = "month_key") val monthKey: String,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
)

/** 课程成绩与学分记录（GPA 绩点测算与目标推演）。 */
@Entity(
    tableName = "course_grade",
    indices = [Index("semester"), Index("created_at")],
)
data class CourseGradeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val credits: Double,
    /** 0.0..100.0 百分制成绩 */
    val score: Double,
    val semester: String = "本学期",
    @ColumnInfo(name = "is_estimated") val isEstimated: Boolean = false,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
)
