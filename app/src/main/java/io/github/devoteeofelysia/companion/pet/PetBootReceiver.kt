package io.github.devoteeofelysia.companion.pet

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings
import io.github.devoteeofelysia.companion.CompanionApp
import io.github.devoteeofelysia.companion.campus.CampusAlarmScheduler
import io.github.devoteeofelysia.companion.campus.LifeGuardPrefs
import io.github.devoteeofelysia.companion.reminder.ReminderScheduler
import io.github.devoteeofelysia.companion.stealth.DormStealthManager
import io.github.devoteeofelysia.companion.study.StudyMonitorService
import io.github.devoteeofelysia.companion.work.NotificationScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 手机开机、系统改时间、时区变化或应用覆盖安装后，
 * 自动恢复全部 AlarmManager 精准唤醒（闹钟/问候/DDL/课表/定时自习）以及开启了自启的桌宠。
 */
class PetBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (
            action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_TIME_CHANGED &&
            action != Intent.ACTION_TIMEZONE_CHANGED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) return

        val app = context.applicationContext as? CompanionApp ?: return

        // 1. 恢复系统级精准问候、早八/深夜守护、宿舍快捷栏、自习室监控与桌面小组件
        NotificationScheduler.ensureScheduled(context)
        LifeGuardPrefs.scheduleAlarms(context, app.container.lifeGuardPrefs.config.value)
        DormStealthManager.syncNotification(context)
        StudyMonitorService.syncRunning(context)
        io.github.devoteeofelysia.companion.widget.EternalWidgetProvider.refreshAll(context)

        // 2. 仅在开机/覆盖安装时恢复自启桌宠
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            val cfg = app.container.petStore.config.value
            if (cfg.enabled && cfg.bootAutoStart && Settings.canDrawOverlays(context)) {
                ElysiaPetOverlayService.syncRunningState(context, true)
            }
        }

        // 3. 异步重排所有自定义提醒、DDL 倒计时与周课表提醒
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                runCatching { ReminderScheduler.rescheduleAll(context, app.container.db.reminderDao()) }
                runCatching {
                    CampusAlarmScheduler.rescheduleAll(
                        context,
                        app.container.db.ddlDao(),
                        app.container.db.courseDao(),
                        app.container.campusPrefs,
                    )
                }
                runCatching {
                    io.github.devoteeofelysia.companion.garden.GardenAlarmScheduler.rescheduleAll(
                        context,
                        app.container.db.letterDao(),
                        app.container.db.specialDayDao(),
                    )
                }
            } finally {
                pending.finish()
            }
        }
    }
}
