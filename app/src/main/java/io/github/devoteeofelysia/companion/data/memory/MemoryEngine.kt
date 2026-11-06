package io.github.devoteeofelysia.companion.data.memory

import android.util.Log
import io.github.devoteeofelysia.companion.data.db.ChatMessageDao
import io.github.devoteeofelysia.companion.data.db.FactDao
import io.github.devoteeofelysia.companion.data.db.FactEntity
import io.github.devoteeofelysia.companion.data.db.SummaryDao
import io.github.devoteeofelysia.companion.data.db.SummaryEntity
import io.github.devoteeofelysia.companion.data.db.SummaryWindowDao
import io.github.devoteeofelysia.companion.data.db.SummaryWindowEntity
import io.github.devoteeofelysia.companion.data.remote.DeepSeekClient
import io.github.devoteeofelysia.companion.data.remote.StreamEvent
import java.util.UUID
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class MemoryEngine(
    private val client: DeepSeekClient,
    private val chatDao: ChatMessageDao,
    private val windowDao: SummaryWindowDao,
    private val summaryDao: SummaryDao,
    private val factDao: FactDao,
    private val modelProvider: suspend () -> String,
    private val usageRecorder: suspend (module: String, model: String, usage: StreamEvent.Usage) -> Unit,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
    }

    /** 把所有 closed 窗口补成摘要。失败的下次再试，不写脏数据。 */
    suspend fun processClosedWindows(): Int {
        val model = modelProvider()
        var done = 0
        windowDao.closedWindows().forEach { window ->
            val ok = runCatching { summarize(window, model) }.getOrDefault(false)
            if (ok) done++
        }
        return done
    }

    private suspend fun summarize(window: SummaryWindowEntity, model: String): Boolean {
        val messages = chatDao.byWindow(window.id)
            .filter { it.content.isNotBlank() && it.status == "done" }
        if (messages.isEmpty()) {
            windowDao.setStatus(window.id, "summarized")
            return false
        }

        val transcript = messages.joinToString("\n") {
            val who = if (it.role == "user") "用户" else "爱莉希雅"
            "$who：${it.content}"
        }

        val (raw, usage) = client
            .completeJson(model = model, system = SUMMARY_SYSTEM, user = transcript, temperature = 0.3)
            .onFailure { Log.w(TAG, "summary call failed: ${it.message}") }
            .getOrThrow()

        Log.d(TAG, "summary raw: ${raw.take(160)}")

        val payload = json.decodeFromString(SummaryPayload.serializer(), extractJson(raw))
        summaryDao.upsert(
            SummaryEntity(
                id = UUID.randomUUID().toString(),
                windowId = window.id,
                windowStart = window.windowStart,
                windowEnd = window.windowEnd,
                summaryText = payload.summary_text.trim(),
                emotionTone = payload.emotion_tone.trim(),
                relationDelta = payload.relation_delta.trim(),
                keyEventsJson = json.encodeToString(payload.key_events),
                sourceMessageCount = messages.size,
                model = model,
                tokenUsage = usage.completion,
                createdAt = System.currentTimeMillis(),
            )
        )
        windowDao.setStatus(window.id, "summarized")
        usageRecorder("summary", model, usage)
        return true
    }

    /** 从一条用户消息里抽事实；失败静默重试一次。 */
    suspend fun extractFacts(userText: String, messageId: Long): Boolean {
        if (userText.trim().length < 4) return false
        val model = modelProvider()

        val first = runCatching {
            client.completeJson(model, FACT_SYSTEM, userText, temperature = 0.1).getOrThrow()
        }
        val result = first.getOrNull() ?: runCatching {
            client.completeJson(model, FACT_SYSTEM, userText, temperature = 0.1).getOrThrow()
        }.getOrNull()
        if (result == null) {
            Log.w(TAG, "fact call failed: ${first.exceptionOrNull()?.message}")
            return false
        }

        val (raw, usage) = result
        Log.d(TAG, "fact raw: ${raw.take(200)}")
        val payload = runCatching {
            json.decodeFromString(FactPayload.serializer(), extractJson(raw))
        }.getOrNull() ?: run {
            Log.w(TAG, "fact parse failed: ${raw.take(200)}")
            return false
        }
        Log.d(TAG, "facts parsed: ${payload.facts.size}")

        val now = System.currentTimeMillis()
        payload.facts.forEach { item ->
            if (item.subject.isBlank() || item.predicate.isBlank() || item.obj.isBlank()) return@forEach
            val existing = factDao.activeByKey(item.subject.trim(), item.predicate.trim())

            // 同一个三元组已经存在：只刷新确认时间
            val same = existing.firstOrNull { it.objectText == item.obj.trim() }
            if (same != null) {
                factDao.update(same.copy(lastConfirmedAt = now))
                return@forEach
            }

            val newId = factDao.insert(
                FactEntity(
                    subject = item.subject.trim(),
                    predicate = item.predicate.trim(),
                    objectText = item.obj.trim(),
                    confidence = item.confidence.coerceIn(0.0, 1.0),
                    firstSeenAt = now,
                    lastConfirmedAt = now,
                    expiresAt = null,
                    status = "active",
                    sourceMessageId = messageId,
                )
            )
            // 冲突：同 subject+predicate 的旧事实标 superseded，不物理删
            existing.forEach { old -> factDao.update(old.copy(status = "superseded", supersededBy = newId)) }
        }

        usageRecorder("fact", model, usage)
        return true
    }

    private fun extractJson(raw: String): String {
        val trimmed = raw.trim()
        val start = trimmed.indexOf('{')
        val end = trimmed.lastIndexOf('}')
        return if (start >= 0 && end > start) trimmed.substring(start, end + 1) else trimmed
    }

    companion object {
        private const val TAG = "ElysiaMemory"

        private val SUMMARY_SYSTEM = """
你是记忆整理助手。请把这段角色对话压缩成一条摘要，输出 JSON：
{"summary_text": "80 字以内的第三人称摘要", "emotion_tone": "情绪基调，10 字以内", "relation_delta": "关系变化，10 字以内，无变化写平稳", "key_events": ["关键事件1", "关键事件2"]}
只输出 JSON，不要解释。
""".trimIndent()

        private val FACT_SYSTEM = """
你是一个事实抽取器。从用户的话里只抽取明确、长期有效的事实，不要推测。
输出 JSON：{"facts":[{"subject":"用户或相关对象","predicate":"关系/属性/偏好","object":"值","confidence":0.0-1.0,"expires_at":null}]}
没有明确事实就返回 {"facts":[]}。只输出 JSON。
""".trimIndent()
    }
}

@Serializable
private data class SummaryPayload(
    val summary_text: String = "",
    val emotion_tone: String = "",
    val relation_delta: String = "",
    val key_events: List<String> = emptyList(),
)

@Serializable
private data class FactPayload(val facts: List<FactItem> = emptyList())

@Serializable
private data class FactItem(
    val subject: String = "",
    val predicate: String = "",
    @SerialName("object") val obj: String = "",
    val confidence: Double = 0.5,
    @SerialName("expires_at") val expiresAt: String? = null,
)
