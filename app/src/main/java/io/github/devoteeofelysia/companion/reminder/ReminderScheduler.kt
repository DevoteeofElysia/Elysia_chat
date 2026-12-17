package io.github.devoteeofelysia.companion.reminder

import android.content.Context
import androidx.work.WorkManager
import io.github.devoteeofelysia.companion.data.db.ReminderDao
import io.github.devoteeofelysia.companion.data.db.ReminderEntity
import io.github.devoteeofelysia.companion.data.reminder.ReminderTime
import io.github.devoteeofelysia.companion.exact.ExactAlarmScheduler
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * 升级为系统级 AlarmManager 精准唤醒调度：
 * - 响铃提醒走 setAlarmClock（锁屏/杀后台/Doze 均 100% 准时响铃）；
 * - 静音提醒走 setExactAndAllowWhileIdle（不打开应用也准点弹出）。
 */
object ReminderScheduler {

    const val KEY_ID = "reminder_id"

    fun schedule(context: Context, reminder: ReminderEntity) {
        // 清理旧版 WorkManager 遗留任务，防止双响
        runCatching { WorkManager.getInstance(context).cancelUniqueWork("reminder_${reminder.id}") }

        val intent = ExactAlarmScheduler.buildReceiverIntent(
            context,
            ExactAlarmScheduler.KIND_REMINDER,
            id = reminder.id,
        )
        val reqCode = ExactAlarmScheduler.reqReminder(reminder.id)
        if (!reminder.enabled) {
            ExactAlarmScheduler.cancel(context, reqCode, intent)
            return
        }
        val now = LocalDateTime.now()
        val next = ReminderTime.nextTrigger(reminder, now) ?: run {
            ExactAlarmScheduler.cancel(context, reqCode, intent)
            return
        }
        val triggerAt = next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        if (reminder.ring) {
            ExactAlarmScheduler.scheduleAlarmClock(context, reqCode, triggerAt, intent)
        } else {
            ExactAlarmScheduler.scheduleExactIdle(context, reqCode, triggerAt, intent)
        }
    }

    fun cancel(context: Context, id: Long) {
        runCatching { WorkManager.getInstance(context).cancelUniqueWork("reminder_$id") }
        val intent = ExactAlarmScheduler.buildReceiverIntent(
            context,
            ExactAlarmScheduler.KIND_REMINDER,
            id = id,
        )
        ExactAlarmScheduler.cancel(context, ExactAlarmScheduler.reqReminder(id), intent)
    }

    suspend fun rescheduleAll(context: Context, dao: ReminderDao) {
        dao.allEnabled().forEach { schedule(context, it) }
    }
}
