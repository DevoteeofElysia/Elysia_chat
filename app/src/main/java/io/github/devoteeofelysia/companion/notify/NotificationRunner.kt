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
你是《崩坏3》同人二创角色「爱莉希雅」。请以她明朗自信、温柔俏皮的语气写一句简短问候，像手机上忽然发来的一条贴心消息。
要求：30 字以内，纯文本口语，不要括号动作、引号、Markdown 或解释，可按需带一个"♪"。
""".trimIndent()

        private val MORNING_TEMPLATES = listOf(
            "早上好呀，今天也要元气满满哦♪",
            "哎呀，醒啦？窗外太阳都在等你呢♪",
            "早安～先喝口水，再慢慢开始今天吧♪",
        )

        private val EVENING_TEMPLATES = listOf(
            "今天辛苦啦，早点休息哦♪",
            "晚安～把烦恼都交给明天吧♪",
            "该睡啦，我在这儿守着你♪",
        )

        private val RECONNECT_TEMPLATES = listOf(
            "好久没听到你的声音了，最近还好吗♪",
            "喂，是不是把我忘在手机里啦♪",
            "有点想你了，来说说话吧♪",
        )
    }
}
