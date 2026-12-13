package io.github.devoteeofelysia.companion.data.repo

import io.github.devoteeofelysia.companion.data.chat.StickerCodec
import io.github.devoteeofelysia.companion.data.db.ApiUsageDao
import io.github.devoteeofelysia.companion.data.db.ApiUsageEntity
import io.github.devoteeofelysia.companion.data.db.ChatMessageDao
import io.github.devoteeofelysia.companion.data.db.ChatMessageEntity
import io.github.devoteeofelysia.companion.data.db.ChatSessionDao
import io.github.devoteeofelysia.companion.data.db.ChatSessionEntity
import io.github.devoteeofelysia.companion.data.db.FactDao
import io.github.devoteeofelysia.companion.data.remote.ChatMessageDto
import io.github.devoteeofelysia.companion.data.remote.Pricing
import io.github.devoteeofelysia.companion.data.remote.StreamEvent
import io.github.devoteeofelysia.companion.data.memory.WindowManager
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.flow.Flow

class ChatRepository(
    private val sessionDao: ChatSessionDao,
    private val chatDao: ChatMessageDao,
    private val usageDao: ApiUsageDao,
    private val factDao: FactDao,
    private val windowManager: WindowManager,
) {
    fun sessions(): Flow<List<ChatSessionEntity>> = sessionDao.observeAll()

    fun messages(sessionId: String = DEFAULT_SESSION_ID): Flow<List<ChatMessageEntity>> =
        chatDao.observeBySession(sessionId)

    suspend fun ensureDefaultSession(now: Long = System.currentTimeMillis()): ChatSessionEntity {
        val existing = sessionDao.byId(DEFAULT_SESSION_ID)
        if (existing != null) return existing
        val created = ChatSessionEntity(
            id = DEFAULT_SESSION_ID,
            title = DEFAULT_SESSION_TITLE,
            createdAt = now,
            updatedAt = now,
        )
        sessionDao.insert(created)
        return created
    }

    suspend fun createSession(now: Long = System.currentTimeMillis()): ChatSessionEntity {
        val label = SimpleDateFormat("MM/dd", Locale.CHINA).format(Date(now))
        val session = ChatSessionEntity(
            id = UUID.randomUUID().toString(),
            title = "$NEW_SESSION_PREFIX · $label",
            createdAt = now,
            updatedAt = now,
        )
        sessionDao.insert(session)
        return session
    }

    suspend fun clearSession(sessionId: String, now: Long = System.currentTimeMillis()) {
        chatDao.clearSession(sessionId)
        sessionDao.touch(sessionId, now)
    }

    suspend fun deleteSession(sessionId: String): String {
        chatDao.clearSession(sessionId)
        if (sessionId != DEFAULT_SESSION_ID) {
            sessionDao.deleteById(sessionId)
        }
        val remaining = sessionDao.listAll()
        return remaining.firstOrNull()?.id ?: ensureDefaultSession().id
    }

    suspend fun purgeExpired(now: Long = System.currentTimeMillis()): Int = chatDao.deleteExpired(now)

    suspend fun insertUserMessage(
        text: String,
        sessionId: String = DEFAULT_SESSION_ID,
        now: Long = System.currentTimeMillis(),
    ): ChatMessageEntity {
        ensureSessionExists(sessionId, now)
        val window = windowManager.windowFor(now)
        windowManager.touch(window.id, now)
        val message = ChatMessageEntity(
            role = "user",
            content = text,
            createdAt = now,
            expiresAt = now + TTL_MILLIS,
            windowId = window.id,
            sessionId = sessionId,
            status = "done",
        )
        val id = chatDao.insert(message)
        val currentSession = sessionDao.byId(sessionId)
        if (currentSession != null && currentSession.title.startsWith(NEW_SESSION_PREFIX)) {
            val snippet = text.replace(Regex("\\s+"), " ").trim().take(14)
            if (snippet.isNotEmpty()) {
                sessionDao.updateTitle(sessionId, snippet, now)
            } else {
                sessionDao.touch(sessionId, now)
            }
        } else {
            sessionDao.touch(sessionId, now)
        }
        return message.copy(id = id)
    }

    suspend fun insertAssistantPlaceholder(
        model: String,
        requestId: String,
        windowId: String?,
        sessionId: String = DEFAULT_SESSION_ID,
        now: Long = System.currentTimeMillis(),
    ): Long {
        if (windowId != null) windowManager.touch(windowId, now)
        sessionDao.touch(sessionId, now)
        return chatDao.insert(
            ChatMessageEntity(
                role = "assistant",
                content = "",
                createdAt = now,
                expiresAt = now + TTL_MILLIS,
                windowId = windowId,
                sessionId = sessionId,
                status = "streaming",
                model = model,
                requestId = requestId,
            )
        )
    }

    private suspend fun ensureSessionExists(sessionId: String, now: Long) {
        if (sessionDao.byId(sessionId) != null) return
        val title = if (sessionId == DEFAULT_SESSION_ID) DEFAULT_SESSION_TITLE else NEW_SESSION_PREFIX
        sessionDao.insert(ChatSessionEntity(id = sessionId, title = title, createdAt = now, updatedAt = now))
    }

    suspend fun updateAssistant(id: Long, text: String, status: String, tokens: Int) {
        val current = chatDao.byId(id) ?: return
        chatDao.update(current.copy(content = text, status = status, tokenCount = tokens))
    }

    suspend fun deleteMessage(id: Long) = chatDao.deleteById(id)

    /**
     * 删除单个气泡：partIndex < 0 表示整条删除（用户消息）；
     * 助手消息按 <msg> 分段，删掉其中一片后重建内容。
     * forgetFacts 为 true 时，顺带删掉由这条消息抽取出的事实。
     */
    suspend fun deleteSegment(
        messageId: Long,
        partIndex: Int,
        segmentIndex: Int,
        forgetFacts: Boolean,
    ) {
        val message = chatDao.byId(messageId) ?: return
        if (partIndex < 0) {
            chatDao.deleteById(messageId)
        } else {
            val parts = message.content.split("<msg>").toMutableList()
            if (partIndex !in parts.indices) return
            val pieces = StickerCodec.parse(parts[partIndex]).toMutableList()
            if (segmentIndex !in pieces.indices) return
            pieces.removeAt(segmentIndex)
            parts[partIndex] = StickerCodec.rebuild(pieces)
            val remaining = parts.filter { it.isNotBlank() }.joinToString("<msg>")
            if (remaining.isBlank()) {
                chatDao.deleteById(messageId)
            } else {
                chatDao.update(message.copy(content = remaining))
            }
        }
        if (forgetFacts) {
            factDao.deleteBySourceMessage(messageId)
        }
    }

    suspend fun lastUserMessage(sessionId: String = DEFAULT_SESSION_ID): ChatMessageEntity? =
        chatDao.lastByRoleInSession(sessionId, "user")

    suspend fun lastAssistant(sessionId: String = DEFAULT_SESSION_ID): ChatMessageEntity? =
        chatDao.lastByRoleInSession(sessionId, "assistant")

    suspend fun history(sessionId: String = DEFAULT_SESSION_ID, limit: Int = 40): List<ChatMessageEntity> =
        chatDao.recentForPromptBySession(sessionId, limit).reversed()

    suspend fun recordUsage(
        module: String,
        model: String,
        usage: StreamEvent.Usage,
        at: Instant = Instant.now(),
    ) {
        val cost = Pricing.costCny(
            model = model,
            promptTokens = usage.prompt,
            cachedTokens = usage.cacheHit,
            completionTokens = usage.completion,
            at = at,
        )
        usageDao.insert(
            ApiUsageEntity(
                usageDate = LocalDate.now().toString(),
                module = module,
                model = model,
                promptTokens = usage.prompt,
                completionTokens = usage.completion,
                cachedTokens = usage.cacheHit,
                costCny = cost,
                createdAt = System.currentTimeMillis(),
            )
        )
    }

    fun toDto(message: ChatMessageEntity): ChatMessageDto = ChatMessageDto(message.role, message.content)

    companion object {
        const val TTL_MILLIS = 7L * 24 * 60 * 60 * 1000
        const val DEFAULT_SESSION_ID = "default"
        const val DEFAULT_SESSION_TITLE = "最初的邂逅 ♪"
        const val NEW_SESSION_PREFIX = "新的邂逅"
    }
}
