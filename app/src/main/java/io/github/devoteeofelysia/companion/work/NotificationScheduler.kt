package io.github.devoteeofelysia.companion.work

import android.content.Context
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import io.github.devoteeofelysia.companion.exact.ExactAlarmScheduler
import io.github.devoteeofelysia.companion.notify.NotificationRunner
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * 早安 / 晚安 / 久未联系问候升级为系统级 AlarmManager.setExactAndAllowWhileIdle，
 * 不打开应用、锁屏待机也能准点弹出爱莉的问候。
 */
object NotificationScheduler {

    fun ensureScheduled(context: Context) {
        scheduleNext(context, NotificationRunner.MORNING, 7, 30)
        scheduleNext(context, NotificationRunner.EVENING, 22, 30)
        scheduleNext(context, NotificationRunner.RECONNECT, 12, 0)
    }

    fun scheduleNext(context: Context, type: String) {
        when (type) {
            NotificationRunner.MORNING -> scheduleNext(context, type, 7, 30)
            NotificationRunner.EVENING -> scheduleNext(context, type, 22, 30)
            else -> scheduleNext(context, type, 12, 0)
        }
    }

    /** 调试用：立刻跑一次，跳过时间检查。 */
    fun runNow(context: Context, type: String) {
        val request = OneTimeWorkRequestBuilder<CompanionNotificationWorker>()
            .setInputData(
                workDataOf(
                    CompanionNotificationWorker.KEY_TYPE to type,
                    CompanionNotificationWorker.KEY_FORCE to true,
                )
            )
            .build()
        WorkManager.getInstance(context).enqueue(request)
    }

    private fun scheduleNext(context: Context, type: String, hour: Int, minute: Int) {
        runCatching { WorkManager.getInstance(context).cancelUniqueWork("notify_$type") }
        val triggerAt = nextTriggerMillis(hour, minute)
        val intent = ExactAlarmScheduler.buildReceiverIntent(
            context,
            ExactAlarmScheduler.KIND_GREETING,
            tag = type,
        )
        ExactAlarmScheduler.scheduleExactIdle(
            context,
            ExactAlarmScheduler.reqGreeting(type),
            triggerAt,
            intent,
        )
    }

    private fun nextTriggerMillis(hour: Int, minute: Int): Long {
        val now = LocalDateTime.now()
        var target = now.toLocalDate().atTime(hour, minute)
        if (!target.isAfter(now)) target = target.plusDays(1)
        return target.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }
}
