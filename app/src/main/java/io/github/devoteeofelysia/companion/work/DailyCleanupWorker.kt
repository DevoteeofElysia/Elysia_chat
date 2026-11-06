package io.github.devoteeofelysia.companion.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.devoteeofelysia.companion.CompanionApp
import java.time.Duration
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

/** 每天凌晨清一次过期的原始消息（不依赖用户打开 App）。 */
class DailyCleanupWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as CompanionApp
        runCatching { app.container.chatRepository.purgeExpired() }
        return Result.success()
    }
}

object CleanupScheduler {

    fun ensureScheduled(context: Context) {
        val now = LocalDateTime.now()
        var target = now.toLocalDate().atTime(3, 0)
        if (!target.isAfter(now)) target = target.plusDays(1)
        val delay = Duration.between(now, target).toMillis()

        val request = PeriodicWorkRequestBuilder<DailyCleanupWorker>(1, TimeUnit.DAYS)
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .addTag("daily_cleanup")
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "daily_cleanup",
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }
}
