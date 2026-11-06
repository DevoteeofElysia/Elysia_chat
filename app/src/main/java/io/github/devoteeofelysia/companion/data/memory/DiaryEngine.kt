package io.github.devoteeofelysia.companion.data.memory

import io.github.devoteeofelysia.companion.data.db.EmotionDiaryDao
import io.github.devoteeofelysia.companion.data.db.EmotionDiaryEntity
import io.github.devoteeofelysia.companion.data.db.SummaryDao
import io.github.devoteeofelysia.companion.data.remote.DeepSeekClient
import io.github.devoteeofelysia.companion.data.remote.StreamEvent
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * 情绪日记：每天一条 auto 条目，auto_key = auto:YYYY-MM-DD，重复生成走 UPSERT；
 * 用户手动编辑过就不再覆盖。
 */
class DiaryEngine(
    private val client: DeepSeekClient,
    private val summaryDao: SummaryDao,
    private val diaryDao: EmotionDiaryDao,
    private val modelProvider: suspend () -> String,
    private val usageRecorder: suspend (module: String, model: String, usage: StreamEvent.Usage) -> Unit,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
    }

    suspend fun generateAuto(date: LocalDate = LocalDate.now()): Boolean {
        val key = "auto:$date"
        val existing = diaryDao.byAutoKey(key)
        if (existing?.userEdited == true) return false

        val zone = ZoneId.systemDefault()
        val dayStart = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val summaries = summaryDao.between(dayStart, dayStart + DAY_MILLIS)
        if (summaries.isEmpty()) return false

        val model = modelProvider()
        val transcript = summaries.joinToString("\n") { it.summaryText }
        val (raw, usage) = client
            .completeJson(model = model, system = SYSTEM, user = transcript, temperature = 0.2, maxTokens = 300)
            .getOrThrow()

        val payload = json.decodeFromString(DiaryPayload.serializer(), extractJson(raw))
        val now = System.currentTimeMillis()
        diaryDao.upsert(
            EmotionDiaryEntity(
                id = existing?.id ?: 0L,
                diaryDate = date.toString(),
                entryType = "auto",
                moodLabel = payload.mood_label.trim().take(6),
                moodIntensity = payload.intensity.coerceIn(1, 5),
                note = payload.evidence.trim(),
                tagsJson = json.encodeToString(payload.tags),
                autoKey = key,
                sourceSummaryIdsJson = json.encodeToString(summaries.map { it.id }),
                modelRawJson = raw,
                confidence = payload.confidence.coerceIn(0.0, 1.0),
                createdAt = existing?.createdAt ?: now,
                updatedAt = now,
                userEdited = false,
            )
        )
        usageRecorder("diary", model, usage)
        return true
    }

    fun autoKeyFor(date: LocalDate): String = "auto:$date"

    private fun extractJson(raw: String): String {
        val trimmed = raw.trim()
        val start = trimmed.indexOf('{')
        val end = trimmed.lastIndexOf('}')
        return if (start >= 0 && end > start) trimmed.substring(start, end + 1) else trimmed
    }

    companion object {
        private const val DAY_MILLIS = 24L * 60 * 60 * 1000

        private val SYSTEM = """
你是情绪记录助手。根据今天这段对话摘要，输出一条情绪日记 JSON：
{"mood_label":"2-6 个字的自由标签","intensity":1-5,"evidence":"一句依据，30 字以内","tags":["最多 3 个"],"confidence":0.0-1.0}
不预设标签，不做医学诊断；信息不足就降低 confidence。只输出 JSON，不要解释。
""".trimIndent()
    }
}

@Serializable
private data class DiaryPayload(
    val mood_label: String = "平静",
    val intensity: Int = 3,
    val evidence: String = "",
    val tags: List<String> = emptyList(),
    val confidence: Double = 0.5,
)
