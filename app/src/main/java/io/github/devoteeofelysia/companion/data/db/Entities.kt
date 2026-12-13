package io.github.devoteeofelysia.companion.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** 聊天篇章（多窗口会话）。 */
@Entity(
    tableName = "chat_session",
    indices = [Index("updated_at")],
)
data class ChatSessionEntity(
    @PrimaryKey val id: String,
    val title: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

/** 原始聊天消息：7 天 TTL，不加密。 */
@Entity(
    tableName = "chat_message",
    indices = [Index("created_at"), Index("expires_at"), Index("window_id"), Index("session_id")],
)
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** user / assistant */
    val role: String,
    val content: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "expires_at") val expiresAt: Long,
    @ColumnInfo(name = "window_id") val windowId: String? = null,
    @ColumnInfo(name = "session_id", defaultValue = "default") val sessionId: String = "default",
    /** sending / streaming / done / interrupted / error */
    val status: String = "done",
    @ColumnInfo(name = "token_count") val tokenCount: Int = 0,
    val model: String? = null,
    @ColumnInfo(name = "request_id") val requestId: String? = null,
)

/** 固定 60 分钟窗口。 */
@Entity(
    tableName = "summary_window",
    indices = [Index("status"), Index("window_end")],
)
data class SummaryWindowEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "window_start") val windowStart: Long,
    @ColumnInfo(name = "window_end") val windowEnd: Long,
    /** open / closed / summarized */
    val status: String,
    @ColumnInfo(name = "message_count") val messageCount: Int = 0,
    @ColumnInfo(name = "last_message_at") val lastMessageAt: Long? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

/** 每窗口一条摘要，window_id 唯一。 */
@Entity(
    tableName = "summary",
    indices = [Index(value = ["window_id"], unique = true), Index("window_end")],
)
data class SummaryEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "window_id") val windowId: String,
    @ColumnInfo(name = "window_start") val windowStart: Long,
    @ColumnInfo(name = "window_end") val windowEnd: Long,
    @ColumnInfo(name = "summary_text") val summaryText: String,
    @ColumnInfo(name = "emotion_tone") val emotionTone: String,
    @ColumnInfo(name = "relation_delta") val relationDelta: String,
    @ColumnInfo(name = "key_events_json") val keyEventsJson: String,
    @ColumnInfo(name = "source_message_count") val sourceMessageCount: Int,
    val model: String,
    @ColumnInfo(name = "token_usage") val tokenUsage: Int,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

/** 事实三元组：冲突标 superseded，不物理删除。 */
@Entity(
    tableName = "fact",
    indices = [
        Index("subject", "predicate", "status"),
        Index("last_confirmed_at"),
        Index("expires_at"),
    ],
)
data class FactEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val subject: String,
    val predicate: String,
    @ColumnInfo(name = "object") val objectText: String,
    val confidence: Double,
    @ColumnInfo(name = "first_seen_at") val firstSeenAt: Long,
    @ColumnInfo(name = "last_confirmed_at") val lastConfirmedAt: Long,
    @ColumnInfo(name = "expires_at") val expiresAt: Long? = null,
    /** active / superseded / conflicted */
    val status: String = "active",
    @ColumnInfo(name = "superseded_by") val supersededBy: Long? = null,
    /** 原文 7 天后删除，这里只留 id，不建外键 */
    @ColumnInfo(name = "source_message_id") val sourceMessageId: Long? = null,
    @ColumnInfo(name = "source_summary_id") val sourceSummaryId: String? = null,
    val notes: String? = null,
)

/** 只索引 fact / summary 的向量。v1 先建表不填。 */
@Entity(
    tableName = "memory_vector",
    indices = [Index("owner_type", "owner_id")],
)
data class MemoryVectorEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "owner_type") val ownerType: String,
    @ColumnInfo(name = "owner_id") val ownerId: String,
    val embedding: ByteArray,
    val dim: Int,
    val model: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

/** 情绪日记：auto 条目按天唯一，UPSERT。 */
@Entity(
    tableName = "emotion_diary",
    indices = [Index("diary_date"), Index(value = ["auto_key"], unique = true)],
)
data class EmotionDiaryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "diary_date") val diaryDate: String,
    /** auto / manual */
    @ColumnInfo(name = "entry_type") val entryType: String,
    @ColumnInfo(name = "mood_label") val moodLabel: String,
    @ColumnInfo(name = "mood_intensity") val moodIntensity: Int,
    val note: String = "",
    @ColumnInfo(name = "tags_json") val tagsJson: String = "[]",
    /** auto:YYYY-MM-DD；手动条目为 null */
    @ColumnInfo(name = "auto_key") val autoKey: String? = null,
    @ColumnInfo(name = "source_summary_ids_json") val sourceSummaryIdsJson: String = "[]",
    @ColumnInfo(name = "model_raw_json") val modelRawJson: String? = null,
    val confidence: Double = 0.0,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    /** 用户手动编辑过，自动生成不再覆盖 */
    @ColumnInfo(name = "user_edited") val userEdited: Boolean = false,
)

/** 主动通知日志。 */
@Entity(
    tableName = "proactive_notification_log",
    indices = [Index("scheduled_at"), Index("status")],
)
data class ProactiveNotificationLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** morning / evening / reconnect */
    val type: String,
    @ColumnInfo(name = "scheduled_at") val scheduledAt: Long,
    @ColumnInfo(name = "sent_at") val sentAt: Long? = null,
    val status: String,
    @ColumnInfo(name = "message_text") val messageText: String? = null,
    @ColumnInfo(name = "counts_toward_limit") val countsTowardLimit: Boolean = true,
    @ColumnInfo(name = "suppress_reason") val suppressReason: String? = null,
)

/** 按模块统计的用量与费用。 */
@Entity(
    tableName = "api_usage",
    indices = [Index("usage_date")],
)
data class ApiUsageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** yyyy-MM-dd（本地时区） */
    @ColumnInfo(name = "usage_date") val usageDate: String,
    /** chat / fact / summary / diary / notify */
    val module: String,
    val model: String,
    @ColumnInfo(name = "prompt_tokens") val promptTokens: Int,
    @ColumnInfo(name = "completion_tokens") val completionTokens: Int,
    @ColumnInfo(name = "cached_tokens") val cachedTokens: Int = 0,
    @ColumnInfo(name = "cost_cny") val costCny: Double,
    @ColumnInfo(name = "request_id") val requestId: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)
