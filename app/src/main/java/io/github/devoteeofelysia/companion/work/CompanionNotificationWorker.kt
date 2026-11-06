package io.github.devoteeofelysia.companion.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import io.github.devoteeofelysia.companion.CompanionApp
import io.github.devoteeofelysia.companion.notify.NotificationRunner

class CompanionNotificationWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val type = inputData.getString(KEY_TYPE) ?: NotificationRunner.MORNING
        val force = inputData.getBoolean(KEY_FORCE, false)
        val app = applicationContext as CompanionApp

        val ok = runCatching {
            NotificationRunner(app.container, applicationContext).run(type, force)
        }.isSuccess

        if (!force) {
            NotificationScheduler.scheduleNext(applicationContext, type)
        }
        return if (ok) Result.success() else Result.retry()
    }

    companion object {
        const val KEY_TYPE = "type"
        const val KEY_FORCE = "force"
    }
}
