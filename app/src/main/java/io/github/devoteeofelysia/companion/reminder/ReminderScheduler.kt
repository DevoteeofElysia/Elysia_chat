package io.github.devoteeofelysia.companion.reminder

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import io.github.devoteeofelysia.companion.data.db.ReminderDao
import io.github.devoteeofelysia.companion.data.db.ReminderEntity
import io.github.devoteeofelysia.companion.data.reminder.ReminderTime
import java.time.Duration
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

object ReminderScheduler {

    private const val TAG = "reminder"
    const val KEY_ID = "reminder_id"

    fun schedule(context: Context, reminder: ReminderEntity) {
        val workManager = WorkManager.getInstance(context)
        val name = uniqueName(reminder.id)
        if (!reminder.enabled) {
            workManager.cancelUniqueWork(name)
            return
        }
        val now = LocalDateTime.now()
        val next = ReminderTime.nextTrigger(reminder, now) ?: run {
            workManager.cancelUniqueWork(name)
            return
        }
        val delay = Duration.between(now, next).toMillis().coerceAtLeast(0)

        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setInputData(workDataOf(KEY_ID to reminder.id))
            .addTag(TAG)
            .build()

        workManager.enqueueUniqueWork(name, ExistingWorkPolicy.REPLACE, request)
    }

    fun cancel(context: Context, id: Long) {
        WorkManager.getInstance(context).cancelUniqueWork(uniqueName(id))
    }

    suspend fun rescheduleAll(context: Context, dao: ReminderDao) {
        dao.allEnabled().forEach { schedule(context, it) }
    }

    private fun uniqueName(id: Long): String = "reminder_$id"
}
