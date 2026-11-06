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
你是爱莉希雅，崩坏3同人二创角色。用户给你设了一个提醒事件，时间到了，请用她的语气提醒用户。
自信、俏皮、有温度，带"♪"，不超过 30 个字；要点到事件内容，但不要像冷冰冰的日程助手。
只输出这一句话，不要引号，不要解释。
""".trimIndent()
    }
}
