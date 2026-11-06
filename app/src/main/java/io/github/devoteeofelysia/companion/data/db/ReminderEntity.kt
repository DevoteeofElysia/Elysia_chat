package io.github.devoteeofelysia.companion.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 用户自定义提醒：一天可以有多个时间点，通知与响铃各自独立。
 */
@Entity(
    tableName = "reminder",
    indices = [Index("enabled")],
)
data class ReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** 事件描述，如「吃药」「开会」「叫她起床」 */
    val title: String,
    /** once / daily / weekly */
    @ColumnInfo(name = "repeat_type") val repeatType: String = "daily",
    /** weekly 用，1=周一 … 7=周日，逗号分隔 */
    val weekdays: String = "",
    /** 一天内的多个时间点，"08:00,21:30" */
    val times: String = "08:00",
    /** once 用，yyyy-MM-dd；不填则取最近的未来时间 */
    @ColumnInfo(name = "once_date") val onceDate: String? = null,
    val notify: Boolean = true,
    val ring: Boolean = false,
    val enabled: Boolean = true,
    @ColumnInfo(name = "last_fired_at") val lastFiredAt: Long? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)
