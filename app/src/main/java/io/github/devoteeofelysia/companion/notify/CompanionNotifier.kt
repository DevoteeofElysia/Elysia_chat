package io.github.devoteeofelysia.companion.notify

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import io.github.devoteeofelysia.companion.CompanionApp
import io.github.devoteeofelysia.companion.MainActivity
import io.github.devoteeofelysia.companion.R
import io.github.devoteeofelysia.companion.campus.AlertMode
import io.github.devoteeofelysia.companion.ui.alarm.ReminderAlarmActivity

object CompanionNotifier {

    const val CHANNEL_ID = "companion_messages"
    const val CHANNEL_SILENT_ID = "companion_messages_silent"
    const val REMINDER_CHANNEL_ID = "reminder_notify"
    const val REMINDER_ALARM_CHANNEL_ID = "reminder_alarm"
    const val CAMPUS_CHANNEL_ID = "campus_alerts_vibrate"
    const val CAMPUS_SILENT_CHANNEL_ID = "campus_alerts_silent"
    private const val TITLE = "爱莉希雅给你留了句话"

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "陪伴消息",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "早安、晚安和久未联系的问候"
            lockscreenVisibility = Notification.VISIBILITY_SECRET
            enableVibration(true)
        }
        manager.createNotificationChannel(channel)

        val silentCompanion = NotificationChannel(
            CHANNEL_SILENT_ID,
            "陪伴消息（静默无声）",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "会议/静音模式下的陪伴问候，无铃声无震动"
            lockscreenVisibility = Notification.VISIBILITY_SECRET
            setSound(null, null)
            enableVibration(false)
        }
        manager.createNotificationChannel(silentCompanion)

        val reminder = NotificationChannel(
            REMINDER_CHANNEL_ID,
            "自定义提醒",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "你设置的事件提醒"
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            enableVibration(true)
        }
        manager.createNotificationChannel(reminder)

        // 同时响铃时用静音渠道，声音交给 ReminderRinger，避免双响
        val alarm = NotificationChannel(
            REMINDER_ALARM_CHANNEL_ID,
            "自定义提醒（响铃）",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "响铃提醒，声音由应用播放"
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setSound(null, null)
        }
        manager.createNotificationChannel(alarm)

        val campus = NotificationChannel(
            CAMPUS_CHANNEL_ID,
            "流光日程与课表（震动横幅）",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "课前与日程倒计时顶部横幅，仅轻震动不放铃声"
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setSound(null, null)
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 160, 100, 160)
        }
        manager.createNotificationChannel(campus)

        val campusSilent = NotificationChannel(
            CAMPUS_SILENT_CHANNEL_ID,
            "流光日程与课表（静默无声）",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "开会/上课安全提醒，无声无震动"
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setSound(null, null)
            enableVibration(false)
        }
        manager.createNotificationChannel(campusSilent)
    }

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    fun show(context: Context, text: String) {
        if (!hasPermission(context)) return
        ensureChannel(context)
        val policy = (context.applicationContext as? CompanionApp)?.container?.alertPolicy?.policy?.value
        val effective = policy?.effectiveMode(policy.greetingAlertMode) ?: AlertMode.VIBRATE
        if (effective == AlertMode.OFF) return
        val silent = effective == AlertMode.SILENT

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val notification = NotificationCompat.Builder(context, if (silent) CHANNEL_SILENT_ID else CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_elysia)
            .setContentTitle(TITLE)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setPriority(if (silent) NotificationCompat.PRIORITY_DEFAULT else NotificationCompat.PRIORITY_HIGH)
            .setSilent(silent)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()

        NotificationManagerCompat.from(context)
            .notify((System.currentTimeMillis() % 100000).toInt(), notification)
    }

    fun title(): String = TITLE

    /** 用户自己设的提醒：标题是事件，正文是角色生成的一句话。 */
    fun showReminder(
        context: Context,
        notificationId: Int,
        eventTitle: String,
        text: String,
        ring: Boolean,
    ) {
        if (!hasPermission(context)) return

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val channel = if (ring) REMINDER_ALARM_CHANNEL_ID else REMINDER_CHANNEL_ID
        val builder = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_elysia)
            .setContentTitle(eventTitle)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(
                if (ring) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_MESSAGE
            )
            .setAutoCancel(true)
            .setContentIntent(pending)

        if (ring) {
            // 闹铃模式：全屏弹出，响铃由应用自己播（约 30 秒后自动停）
            val alarmIntent = Intent(context, ReminderAlarmActivity::class.java).apply {
                putExtra(ReminderAlarmActivity.EXTRA_TITLE, eventTitle)
                putExtra(ReminderAlarmActivity.EXTRA_TEXT, text)
                putExtra(ReminderAlarmActivity.EXTRA_ID, notificationId)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val fullScreen = PendingIntent.getActivity(
                context,
                notificationId + 20_000,
                alarmIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            builder.setFullScreenIntent(fullScreen, true)
        }

        NotificationManagerCompat.from(context).notify(notificationId, builder.build())
    }

    /** 学业提醒（流光日程 / 课前提醒）：按用户选定的提醒方式发送静默通知或震动横幅，绝不误放铃声。 */
    fun showCampusBanner(
        context: Context,
        notificationId: Int,
        title: String,
        body: String,
        alertMode: Int = AlertMode.VIBRATE,
    ) {
        if (!hasPermission(context) || alertMode == AlertMode.OFF) return
        ensureChannel(context)
        val silent = alertMode == AlertMode.SILENT

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val notification = NotificationCompat.Builder(
            context,
            if (silent) CAMPUS_SILENT_CHANNEL_ID else CAMPUS_CHANNEL_ID,
        )
            .setSmallIcon(R.drawable.ic_stat_elysia)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(if (silent) NotificationCompat.PRIORITY_DEFAULT else NotificationCompat.PRIORITY_HIGH)
            .setSilent(silent)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()

        NotificationManagerCompat.from(context).notify(notificationId, notification)
    }
}
