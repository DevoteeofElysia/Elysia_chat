package io.github.devoteeofelysia.companion.work

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import io.github.devoteeofelysia.companion.notify.NotificationRunner
import java.time.Duration
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

object NotificationScheduler {

    private const val TAG = "companion_notify"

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
        val delay = nextDelayMillis(hour, minute)
        val request = OneTimeWorkRequestBuilder<CompanionNotificationWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setInputData(workDataOf(CompanionNotificationWorker.KEY_TYPE to type))
            .addTag(TAG)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "notify_$type",
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    private fun nextDelayMillis(hour: Int, minute: Int): Long {
        val now = LocalDateTime.now()
        var target = now.toLocalDate().atTime(hour, minute)
        if (!target.isAfter(now)) target = target.plusDays(1)
        return Duration.between(now, target).toMillis()
    }
}
