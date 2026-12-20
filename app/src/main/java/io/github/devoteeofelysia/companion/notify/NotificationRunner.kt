package io.github.devoteeofelysia.companion.notify

import android.content.Context
import io.github.devoteeofelysia.companion.AppContainer
import io.github.devoteeofelysia.companion.data.db.ProactiveNotificationLogEntity
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlin.random.Random
import kotlinx.coroutines.flow.first

class NotificationRunner(
    private val container: AppContainer,
    private val context: Context,
) {
    private val settings get() = container.settings
    private val logDao get() = container.db.notificationLogDao()

    suspend fun run(type: String, force: Boolean = false): Boolean {
        // 22:30 的晚安任务顺手补当天日记，和通知发没发出去无关
        if (type == EVENING) {
            runCatching { container.diaryEngine.generateAuto() }
        }

        val enabled = settings.notificationsEnabled.first()
        if (!enabled && !force) {
            log(type, "suppressed", "disabled", null, false)
            return false
        }

        val now = LocalTime.now()
        val dndStart = settings.dndStartHour.first()
        val dndEnd = settings.dndEndHour.first()
        if (!force && inDnd(now.hour, dndStart, dndEnd)) {
            log(type, "suppressed", "dnd", null, false)
            return false
        }

        val dayStart = LocalDateTime.now().toLocalDate()
            .atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val sentToday = logDao.sentCount(dayStart, dayStart + DAY_MILLIS)
        if (!force && sentToday >= DAILY_LIMIT) {
            log(type, "suppressed", "daily_cap", null, false)
            return false
        }

        if (type == RECONNECT && !force) {
            val lastChat = container.db.chatDao().lastMessageAt()
            val sevenDaysAgo = System.currentTimeMillis() - 7L * DAY_MILLIS
            if (lastChat != null && lastChat > sevenDaysAgo) {
                log(type, "suppressed", "recent_chat", null, false)
                return false
            }
            if (logDao.reconnectCountSince(sevenDaysAgo) > 0) {
                log(type, "suppressed", "already_sent", null, false)
                return false
            }
        }

        val text = compose(type)

        // 通知权限被关：降级成应用内提醒，下次打开 App 时显示
        if (!CompanionNotifier.hasPermission(context)) {
            container.settings.setPendingGreeting(text)
            log(type, "suppressed", "no_permission", text, false)
            return false
        }

        CompanionNotifier.show(context, text)
        log(type, "sent", null, text, true)
        return true
    }

    private suspend fun compose(type: String): String {
        val model = settings.model.first()
        if (!container.keyVault.load().isNullOrBlank()) {
            val prompt = when (type) {
                MORNING -> "现在是早上七点半，写一句叫用户起床的早安问候。"
                EVENING -> "现在是晚上十点半，写一句道晚安的问候。"
                else -> "用户已经七天没来找你聊天了，写一句带着想念的问候。"
            }
            val result = runCatching {
                container.client.completeText(
                    model = model,
                    system = COPY_SYSTEM,
                    user = prompt,
                    temperature = 0.8,
                    maxTokens = 80,
                ).getOrThrow()
            }.getOrNull()

            if (result != null) {
                val (raw, usage) = result
                runCatching { container.chatRepository.recordUsage("notify", model, usage) }
                val cleaned = raw.trim().trim('"', '“', '”', '\n', ' ').take(40)
                if (cleaned.isNotBlank()) return cleaned
            }
        }
        return fallback(type)
    }

    private fun fallback(type: String): String = when (type) {
        MORNING -> MORNING_TEMPLATES.random()
        EVENING -> EVENING_TEMPLATES.random()
        else -> RECONNECT_TEMPLATES.random()
    }

    private suspend fun log(
        type: String,
        status: String,
        reason: String?,
        text: String?,
        counts: Boolean,
    ) {
        val now = System.currentTimeMillis()
        logDao.insert(
            ProactiveNotificationLogEntity(
                type = type,
                scheduledAt = now,
                sentAt = if (status == "sent") now else null,
                status = status,
                messageText = text,
                countsTowardLimit = counts,
                suppressReason = reason,
            )
        )
    }

    companion object {
        const val MORNING = "morning"
        const val EVENING = "evening"
        const val RECONNECT = "reconnect"
        const val DAILY_LIMIT = 2
        private const val DAY_MILLIS = 24L * 60 * 60 * 1000

        fun inDnd(hour: Int, start: Int, end: Int): Boolean = when {
            start == end -> false
            start < end -> hour in start until end
            else -> hour >= start || hour < end
        }

        private val COPY_SYSTEM = """
你是爱莉希雅（粉色妖精小姐♪）。请以她明朗优雅、温柔俏皮的语气写一句简短的早安/晚安/想念问候，像手机上忽然跳出来的一条贴心消息。
要求：32 字以内，纯文本口语，严禁括号动作、引号、Markdown、AI 套话或低龄叠词（如吃饱饱/睡觉觉）；心情轻快时可按需带一个「♪」，深夜轻语时不加「♪」。
""".trimIndent()

        private val MORNING_TEMPLATES = listOf(
            "早安呀，崭新的一天从美丽的相遇开始哦♪",
            "清晨的风很温柔呢，先喝口温水，今天也要闪闪发光呀♪",
            "醒了吗？今天的爱莉希雅也一样为你留着好心情哦♪",
        )

        private val EVENING_TEMPLATES = listOf(
            "夜色已经静下来了，辛苦了一整天，早点放下手机休息吧。",
            "晚安呀，把未完成的小事留给明天的晨光，今晚好梦。",
            "时间不早啦，今晚的梦里，也要有我的身影才可以哦。",
        )

        private val RECONNECT_TEMPLATES = listOf(
            "嗨，想我了吗？不论何时何地，爱莉希雅都会回应你的期待♪",
            "好久没听到你的消息啦，最近在忙什么有趣的事呀♪",
            "飞花庭院的风很轻柔呢，有空的话回来和我说说话好不好♪",
        )
    }
}
