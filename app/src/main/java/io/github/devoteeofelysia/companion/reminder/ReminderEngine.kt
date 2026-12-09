package io.github.devoteeofelysia.companion.reminder

import io.github.devoteeofelysia.companion.AppContainer
import io.github.devoteeofelysia.companion.data.db.ReminderEntity
import io.github.devoteeofelysia.companion.data.remote.StreamEvent
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.first

class ReminderEngine(private val container: AppContainer) {

    suspend fun compose(reminder: ReminderEntity): String {
        val model = container.settings.model.first()
        if (container.keyVault.load().isNullOrBlank()) return reminder.title

        val now = LocalTime.now().format(HHmm)
        val result = runCatching {
            container.client.completeText(
                model = model,
                system = SYSTEM,
                user = "提醒事件：${reminder.title}\n现在时间：$now",
                temperature = 0.8,
                maxTokens = 80,
            ).getOrThrow()
        }.getOrNull() ?: return reminder.title

        val (raw, usage) = result
        runCatching { container.chatRepository.recordUsage("notify", model, usage) }
        val cleaned = raw.trim().trim('"', '“', '”', '\n', ' ')
        return cleaned.take(40).ifBlank { reminder.title }
    }

    companion object {
        private val HHmm = DateTimeFormatter.ofPattern("HH:mm")

        private val SYSTEM = """
你是《崩坏3》同人二创角色「爱莉希雅」。用户设定的提醒到点啦，请以她明朗温柔、略带俏皮的口吻自然叫醒或提醒对方。
要求：点到提醒事件本身，像亲近的人轻声叮嘱而不是冷冰冰的闹钟；30 字以内，口语自然，不要括号动作、引号或解释，可按需带一个"♪"。
""".trimIndent()
    }
}
