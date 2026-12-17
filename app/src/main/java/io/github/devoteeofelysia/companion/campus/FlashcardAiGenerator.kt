package io.github.devoteeofelysia.companion.campus

import io.github.devoteeofelysia.companion.AppContainer
import io.github.devoteeofelysia.companion.data.db.FlashcardEntity
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
private data class GeneratedDeckDto(
    val cards: List<GeneratedCardDto> = emptyList(),
)

@Serializable
private data class GeneratedCardDto(
    val front: String = "",
    val back: String = "",
    val tag: String = "笔记闪卡",
)

/**
 * 把课堂笔记 / 重点段落通过 DeepSeek JSON 模式一键拆成 3–6 张高含金量抽背闪卡。
 */
object FlashcardAiGenerator {

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun generateFromNotes(
        container: AppContainer,
        notes: String,
        defaultTag: String,
    ): Result<Int> = runCatching {
        val clean = notes.trim()
        require(clean.length >= 10) { "请先贴一段至少 10 字的课堂笔记或知识点哦♪" }

        val model = container.settings.model.first()
        val system = """
            你是爱莉希雅，请把用户提供的学习笔记拆成 3 到 6 张适合考前抽背的问答闪卡。
            要求：
            1) 严格返回 JSON 对象：{"cards":[{"front":"简洁明确的问题","back":"准确要点、关键公式与一句记忆提示","tag":"科目或主题标签"}]}
            2) 问题精准不啰嗦，答案突出关键词与公式，适合快速自测。
            3) 保持专业准确，语气可以轻盈自然，但不要油腻或过度卖萌。
        """.trimIndent()

        val (raw, usage) = container.client.completeJson(
            model = model,
            system = system,
            user = clean.take(3500),
            temperature = 0.3,
            maxTokens = 1200,
        ).getOrThrow()

        container.chatRepository.recordUsage("flashcard", model, usage)

        val dto = json.decodeFromString(GeneratedDeckDto.serializer(), raw)
        val now = System.currentTimeMillis()
        var inserted = 0
        dto.cards.forEach { c ->
            val f = c.front.trim()
            val b = c.back.trim()
            if (f.isNotEmpty() && b.isNotEmpty()) {
                container.db.flashcardDao().insert(
                    FlashcardEntity(
                        front = f.take(300),
                        back = b.take(1200),
                        tag = c.tag.trim().ifBlank { defaultTag.ifBlank { "笔记闪卡" } }.take(24),
                        nextReviewAt = now,
                        intervalDays = 1,
                        createdAt = now,
                    )
                )
                inserted++
            }
        }
        require(inserted > 0) { "未能从这段内容提取出有效闪卡，换一段试试吧♪" }
        inserted
    }
}
