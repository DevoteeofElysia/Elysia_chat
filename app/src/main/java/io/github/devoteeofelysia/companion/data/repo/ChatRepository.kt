package io.github.devoteeofelysia.companion.data.repo

import io.github.devoteeofelysia.companion.data.db.ApiUsageDao
import io.github.devoteeofelysia.companion.data.db.ApiUsageEntity
import io.github.devoteeofelysia.companion.data.db.ChatMessageDao
import io.github.devoteeofelysia.companion.data.db.ChatMessageEntity
import io.github.devoteeofelysia.companion.data.remote.ChatMessageDto
import io.github.devoteeofelysia.companion.data.remote.Pricing
import io.github.devoteeofelysia.companion.data.remote.StreamEvent
import io.github.devoteeofelysia.companion.data.memory.WindowManager
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

class ChatRepository(
    private val chatDao: ChatMessageDao,
    private val usageDao: ApiUsageDao,
    private val windowManager: WindowManager,
) {
    fun messages(): Flow<List<ChatMessageEntity>> = chatDao.observeAll()

    suspend fun purgeExpired(now: Long = System.currentTimeMillis()): Int = chatDao.deleteExpired(now)

    suspend fun insertUserMessage(text: String, now: Long = System.currentTimeMillis()): ChatMessageEntity {
        val window = windowManager.windowFor(now)
        windowManager.touch(window.id, now)
        val message = ChatMessageEntity(
            role = "user",
            content = text,
            createdAt = now,
            expiresAt = now + TTL_MILLIS,
            windowId = window.id,
            status = "done",
        )
        val id = chatDao.insert(message)
        return message.copy(id = id)
    }

    suspend fun insertAssistantPlaceholder(
        model: String,
        requestId: String,
        windowId: String?,
        now: Long = System.currentTimeMillis(),
    ): Long {
        if (windowId != null) windowManager.touch(windowId, now)
        return chatDao.insert(
            ChatMessageEntity(
                role = "assistant",
                content = "",
                createdAt = now,
                expiresAt = now + TTL_MILLIS,
                windowId = windowId,
                status = "streaming",
                model = model,
                requestId = requestId,
            )
        )
    }

    suspend fun updateAssistant(id: Long, text: String, status: String, tokens: Int) {
        val current = chatDao.byId(id) ?: return
        chatDao.update(current.copy(content = text, status = status, tokenCount = tokens))
    }

    suspend fun deleteMessage(id: Long) = chatDao.deleteById(id)

    suspend fun lastUserMessage(): ChatMessageEntity? = chatDao.lastByRole("user")

    suspend fun lastAssistant(): ChatMessageEntity? = chatDao.lastByRole("assistant")

    suspend fun history(limit: Int = 40): List<ChatMessageEntity> =
        chatDao.recentForPrompt(limit).reversed()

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
    }
}
