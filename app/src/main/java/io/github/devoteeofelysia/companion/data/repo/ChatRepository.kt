package io.github.devoteeofelysia.companion.data.repo

import io.github.devoteeofelysia.companion.data.chat.StickerCodec
import io.github.devoteeofelysia.companion.data.db.ApiUsageDao
import io.github.devoteeofelysia.companion.data.db.ApiUsageEntity
import io.github.devoteeofelysia.companion.data.db.ChatMessageDao
import io.github.devoteeofelysia.companion.data.db.ChatMessageEntity
import io.github.devoteeofelysia.companion.data.db.FactDao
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
    private val factDao: FactDao,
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
