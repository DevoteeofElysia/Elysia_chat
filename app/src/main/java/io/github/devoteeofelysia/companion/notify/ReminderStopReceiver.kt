package io.github.devoteeofelysia.companion.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat

/** 通知栏上的「关闭」：停铃并撤掉通知。 */
class ReminderStopReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        ReminderRinger.stop()
        val id = intent.getIntExtra(EXTRA_ID, -1)
        if (id >= 0) {
            NotificationManagerCompat.from(context).cancel(id)
        }
    }

    companion object {
        const val EXTRA_ID = "stop_id"
    }
}
