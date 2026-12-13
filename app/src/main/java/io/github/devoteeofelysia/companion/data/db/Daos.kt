package io.github.devoteeofelysia.companion.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatSessionDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(session: ChatSessionEntity)

    @Query("SELECT * FROM chat_session ORDER BY updated_at DESC")
    fun observeAll(): Flow<List<ChatSessionEntity>>

    @Query("SELECT * FROM chat_session ORDER BY updated_at DESC")
    suspend fun listAll(): List<ChatSessionEntity>

    @Query("SELECT * FROM chat_session WHERE id = :id")
    suspend fun byId(id: String): ChatSessionEntity?

    @Query("UPDATE chat_session SET title = :title, updated_at = :updatedAt WHERE id = :id")
    suspend fun updateTitle(id: String, title: String, updatedAt: Long)

    @Query("UPDATE chat_session SET updated_at = :updatedAt WHERE id = :id")
    suspend fun touch(id: String, updatedAt: Long)

    @Query("DELETE FROM chat_session WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface ChatMessageDao {
    @Insert
    suspend fun insert(message: ChatMessageEntity): Long

    @Update
    suspend fun update(message: ChatMessageEntity)

    @Query("SELECT * FROM chat_message ORDER BY created_at ASC")
    fun observeAll(): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_message WHERE session_id = :sessionId ORDER BY created_at ASC")
    fun observeBySession(sessionId: String): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_message WHERE id = :id")
    suspend fun byId(id: Long): ChatMessageEntity?

    @Query("DELETE FROM chat_message WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT * FROM chat_message WHERE role = :role ORDER BY created_at DESC LIMIT 1")
    suspend fun lastByRole(role: String): ChatMessageEntity?

    @Query("SELECT * FROM chat_message WHERE session_id = :sessionId AND role = :role ORDER BY created_at DESC LIMIT 1")
    suspend fun lastByRoleInSession(sessionId: String, role: String): ChatMessageEntity?

    @Query("SELECT * FROM chat_message WHERE status IN ('done', 'interrupted') ORDER BY created_at DESC LIMIT :limit")
    suspend fun recentForPrompt(limit: Int): List<ChatMessageEntity>

    @Query(
        "SELECT * FROM chat_message WHERE session_id = :sessionId AND status IN ('done', 'interrupted') " +
            "ORDER BY created_at DESC LIMIT :limit"
    )
    suspend fun recentForPromptBySession(sessionId: String, limit: Int): List<ChatMessageEntity>

    @Query("SELECT * FROM chat_message WHERE window_id = :windowId ORDER BY created_at ASC")
    suspend fun byWindow(windowId: String): List<ChatMessageEntity>

    @Query("DELETE FROM chat_message WHERE expires_at <= :now")
    suspend fun deleteExpired(now: Long): Int

    @Query("SELECT MAX(created_at) FROM chat_message")
    suspend fun lastMessageAt(): Long?

    @Query("DELETE FROM chat_message WHERE session_id = :sessionId")
    suspend fun clearSession(sessionId: String)

    @Query("DELETE FROM chat_message")
    suspend fun clear()
}

@Dao
interface ApiUsageDao {
    @Insert
    suspend fun insert(usage: ApiUsageEntity)

    @Query("SELECT COALESCE(SUM(cost_cny), 0.0) FROM api_usage WHERE usage_date = :date")
    fun observeDailyCost(date: String): Flow<Double>

    @Query("SELECT COALESCE(SUM(cost_cny), 0.0) FROM api_usage WHERE usage_date = :date")
    suspend fun dailyCost(date: String): Double

    @Query("SELECT COALESCE(SUM(cost_cny), 0.0) FROM api_usage WHERE usage_date LIKE :monthPrefix || '%'")
    fun observeMonthCost(monthPrefix: String): Flow<Double>

    @Query(
        "SELECT module AS module, SUM(cost_cny) AS cost, SUM(prompt_tokens) AS promptTokens, " +
            "SUM(completion_tokens) AS completionTokens FROM api_usage " +
            "WHERE usage_date = :date GROUP BY module ORDER BY cost DESC"
    )
    fun observeTodayByModule(date: String): Flow<List<ModuleUsage>>
}

data class ModuleUsage(
    val module: String,
    val cost: Double = 0.0,
    val promptTokens: Int = 0,
    val completionTokens: Int = 0,
)

@Dao
interface NotificationLogDao {
    @Insert
    suspend fun insert(log: ProactiveNotificationLogEntity)

    @Query(
        "SELECT COUNT(*) FROM proactive_notification_log " +
            "WHERE counts_toward_limit = 1 AND status = 'sent' AND sent_at >= :from AND sent_at < :to"
    )
    suspend fun sentCount(from: Long, to: Long): Int

    @Query("SELECT COUNT(*) FROM proactive_notification_log WHERE type = 'reconnect' AND status = 'sent' AND sent_at > :since")
    suspend fun reconnectCountSince(since: Long): Int

    @Query("SELECT * FROM proactive_notification_log ORDER BY scheduled_at DESC LIMIT 50")
    fun observeRecent(): Flow<List<ProactiveNotificationLogEntity>>
}
