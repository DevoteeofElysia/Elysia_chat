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
import io.github.devoteeofelysia.companion.MainActivity
import io.github.devoteeofelysia.companion.R
import io.github.devoteeofelysia.companion.ui.alarm.ReminderAlarmActivity

object CompanionNotifier {

    const val CHANNEL_ID = "companion_messages"
    const val REMINDER_CHANNEL_ID = "reminder_notify"
    const val REMINDER_ALARM_CHANNEL_ID = "reminder_alarm"
    const val CAMPUS_CHANNEL_ID = "campus_alerts"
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
            "学业课表与 DDL 提醒",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "课前 10 分钟与 DDL 截止前 24h/3h 爱莉仿短信提醒"
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 180, 110, 180)
        }
        manager.createNotificationChannel(campus)
    }

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    fun show(context: Context, text: String) {
        if (!hasPermission(context)) return

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_elysia)
            .setContentTitle(TITLE)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            // 锁屏只显示标题，正文隐藏
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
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

    /** 学业提醒（DDL 倒计时 / 课前 10 分钟）：仿短信高优先级顶部横幅。 */
    fun showCampusBanner(
        context: Context,
        notificationId: Int,
        title: String,
        body: String,
    ) {
        if (!hasPermission(context)) return
        ensureChannel(context)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val notification = NotificationCompat.Builder(context, CAMPUS_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_elysia)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()

        NotificationManagerCompat.from(context).notify(notificationId, notification)
    }
}
