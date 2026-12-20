package io.github.devoteeofelysia.companion.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 飞花信箱信件实体（Eternal v1.9.0）：
 * - kind = "capsule"：写给未来的双向时光信（带火漆封存与约定解封时间，解封时爱莉亲笔回信）
 * - kind = "elysia"：爱莉随时写给你的专属来信（可永久珍藏与语音朗读）
 */
@Entity(
    tableName = "elysia_letter",
    indices = [Index("unlock_at"), Index("created_at")],
)
data class ElysiaLetterEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: String,
    val title: String,
    @ColumnInfo(name = "user_content") val userContent: String = "",
    @ColumnInfo(name = "elysia_reply") val elysiaReply: String = "",
    @ColumnInfo(name = "mood_tag") val moodTag: String = "飞花寄语",
    @ColumnInfo(name = "unlock_at") val unlockAt: Long,
    val opened: Boolean = false,
    @ColumnInfo(name = "opened_at") val openedAt: Long? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
)

/**
 * 重要约定与纪念日实体（Eternal v1.9.0）：
 * 生日、重要考试日、回家倒数、与爱莉的特别约定——自动悄悄同步进对话背景与系统级精准提醒。
 */
@Entity(
    tableName = "special_day",
    indices = [Index("date_iso")],
)
data class SpecialDayEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    /** yyyy-MM-dd */
    @ColumnInfo(name = "date_iso") val dateIso: String,
    @ColumnInfo(name = "repeat_yearly") val repeatYearly: Boolean = true,
    @ColumnInfo(name = "icon_tag") val iconTag: String = "✿",
    val note: String = "",
    @ColumnInfo(name = "remind_enabled") val remindEnabled: Boolean = true,
    @ColumnInfo(name = "is_builtin") val isBuiltin: Boolean = false,
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
)
