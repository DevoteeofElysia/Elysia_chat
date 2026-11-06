package io.github.devoteeofelysia.companion.reminder

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import io.github.devoteeofelysia.companion.CompanionApp
import io.github.devoteeofelysia.companion.notify.CompanionNotifier
import io.github.devoteeofelysia.companion.notify.ReminderRinger

class ReminderWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val id = inputData.getLong(ReminderScheduler.KEY_ID, -1)
        if (id <= 0) return Result.success()

        val app = applicationContext as CompanionApp
        val dao = app.container.db.reminderDao()
        val reminder = dao.byId(id) ?: return Result.success()
        if (!reminder.enabled) return Result.success()

        val text = runCatching {
            ReminderEngine(app.container).compose(reminder)
        }.getOrDefault(reminder.title)

        if (reminder.notify) {
            CompanionNotifier.showReminder(
                context = applicationContext,
                notificationId = reminder.id.toInt(),
                eventTitle = reminder.title,
                text = text,
                ring = reminder.ring,
            )
        }
        if (reminder.ring) {
            ReminderRinger.ring(applicationContext, seconds = 30)
        }

        val now = System.currentTimeMillis()
        val updated = if (reminder.repeatType == "once") {
            reminder.copy(enabled = false, lastFiredAt = now)
        } else {
            reminder.copy(lastFiredAt = now)
        }
        dao.update(updated)
        ReminderScheduler.schedule(applicationContext, updated)
        return Result.success()
    }
}
