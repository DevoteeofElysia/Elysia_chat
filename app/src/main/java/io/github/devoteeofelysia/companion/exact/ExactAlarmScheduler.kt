package io.github.devoteeofelysia.companion.exact

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import io.github.devoteeofelysia.companion.MainActivity

/**
 * 系统级精准闹钟与后台唤醒调度器：
 * - 闹铃/强提醒走 AlarmManager.setAlarmClock（系统最高优先级，无视 Doze / 锁屏 / 杀后台）；
 * - 早晚安问候、DDL 倒计时、课前 10 分钟提醒、定时自习唤醒走 setExactAndAllowWhileIdle。
 */
object ExactAlarmScheduler {

    const val EXTRA_KIND = "exact_kind"
    const val EXTRA_ID = "exact_id"
    const val EXTRA_TAG = "exact_tag"

    const val KIND_REMINDER = "reminder"
    const val KIND_GREETING = "greeting"
    const val KIND_DDL_24H = "ddl_24h"
    const val KIND_DDL_3H = "ddl_3h"
    const val KIND_DDL_DUE_RING = "ddl_due_ring"
    const val KIND_CLASS_PRE = "class_pre"
    const val KIND_CLASS_AUTO_STUDY = "class_auto_study"
    const val KIND_STUDY_SCHEDULE = "study_schedule"
    const val KIND_STUDY_WATCHDOG = "study_watchdog"
    const val KIND_EARLY_WAKE = "early_wake"
    const val KIND_NIGHT_GUARD = "night_guard"
    const val KIND_CAPSULE_UNLOCK = "capsule_unlock"
    const val KIND_SPECIAL_DAY = "special_day"

    fun reqReminder(id: Long): Int = 100_000 + (id % 90_000).toInt()
    fun reqGreeting(type: String): Int = when (type) {
        "morning" -> 200_001
        "evening" -> 200_002
        else -> 200_003
    }
    fun reqDdl24h(id: Long): Int = 300_000 + (id % 40_000).toInt()
    fun reqDdl3h(id: Long): Int = 350_000 + (id % 40_000).toInt()
    fun reqDdlDueRing(id: Long): Int = 380_000 + (id % 19_000).toInt()
    fun reqClassPre(id: Long): Int = 400_000 + (id % 40_000).toInt()
    fun reqClassAutoStudy(id: Long): Int = 450_000 + (id % 40_000).toInt()
    fun reqCapsuleUnlock(id: Long): Int = 600_000 + (id % 40_000).toInt()
    fun reqSpecialDay(id: Long): Int = 650_000 + (id % 40_000).toInt()
    const val REQ_STUDY_SCHEDULE = 500_001
    const val REQ_EARLY_WAKE = 500_002
    const val REQ_NIGHT_GUARD = 500_003
    const val REQ_STUDY_WATCHDOG = 500_004

    fun canScheduleExactAlarms(context: Context): Boolean {
        val am = context.getSystemService(AlarmManager::class.java) ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            am.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(PowerManager::class.java) ?: return false
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun openExactAlarmSettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun openBatteryOptimizationSettings(context: Context) {
        val req = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val ok = runCatching { context.startActivity(req) }.isSuccess
        if (!ok) {
            val fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(fallback) }
        }
    }

    fun buildReceiverIntent(
        context: Context,
        kind: String,
        id: Long = 0L,
        tag: String = "",
    ): Intent = Intent(context, ExactAlarmReceiver::class.java).apply {
        action = "io.github.devoteeofelysia.exact.$kind.$id.$tag"
        putExtra(EXTRA_KIND, kind)
        putExtra(EXTRA_ID, id)
        putExtra(EXTRA_TAG, tag)
    }

    fun scheduleAlarmClock(
        context: Context,
        requestCode: Int,
        triggerAtMillis: Long,
        receiverIntent: Intent,
    ) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            receiverIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val showIntent = PendingIntent.getActivity(
            context,
            requestCode,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val safeTrigger = triggerAtMillis.coerceAtLeast(System.currentTimeMillis() + 1_000L)
        if (canScheduleExactAlarms(context)) {
            runCatching {
                am.setAlarmClock(AlarmManager.AlarmClockInfo(safeTrigger, showIntent), pi)
            }.onFailure {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, safeTrigger, pi)
            }
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, safeTrigger, pi)
        }
    }

    fun scheduleExactIdle(
        context: Context,
        requestCode: Int,
        triggerAtMillis: Long,
        receiverIntent: Intent,
    ) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            receiverIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val safeTrigger = triggerAtMillis.coerceAtLeast(System.currentTimeMillis() + 1_000L)
        if (canScheduleExactAlarms(context)) {
            runCatching {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, safeTrigger, pi)
            }.onFailure {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, safeTrigger, pi)
            }
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, safeTrigger, pi)
        }
    }

    fun cancel(context: Context, requestCode: Int, receiverIntent: Intent) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            receiverIntent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        ) ?: return
        am.cancel(pi)
        pi.cancel()
    }
}
