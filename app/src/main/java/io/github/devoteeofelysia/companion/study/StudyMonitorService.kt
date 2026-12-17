package io.github.devoteeofelysia.companion.study

import android.app.AppOpsManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Process
import androidx.core.app.NotificationCompat
import io.github.devoteeofelysia.companion.CompanionApp
import io.github.devoteeofelysia.companion.MainActivity
import io.github.devoteeofelysia.companion.R
import io.github.devoteeofelysia.companion.data.db.FactEntity
import io.github.devoteeofelysia.companion.exact.ExactAlarmScheduler
import io.github.devoteeofelysia.companion.pet.ElysiaPetOverlayService
import io.github.devoteeofelysia.companion.pet.PetTrigger
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * 乐土自习室前台监督服务：
 * - 实时推进番茄钟与课间休息状态，以及定时自习日程接管；
 * - 通过 UsageStatsManager 监测当前前台应用：
 *   1) 命中黑名单 → 立即切回爱莉并弹出全屏「爱莉督学拦截页」；
 *   2) 非白名单普通应用连续停留超上限 → 发送高优先级「爱莉仿短信」顶部横幅通知（再超 5 分钟可自动拉回）；
 * - 完成专注后自动结算打卡统计、奖励桌宠好感/心情并吹喇叭庆祝、可选同步「记忆花笺」。
 */
class StudyMonitorService : Service() {

    private lateinit var store: StudyStore
    private lateinit var app: CompanionApp
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var trackedPkg: String? = null
    private var trackedSince: Long = 0L
    private var overstaySmsSentForSession = false
    private var lastInterceptLaunchAt = 0L

    private val tickRunnable = object : Runnable {
        override fun run() {
            pollOnce()
            mainHandler.postDelayed(this, 1200L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        app = application as CompanionApp
        store = app.container.studyStore
        ensureChannels()
        startForegroundCompat(buildOngoingNotification("爱莉正在为你守护专注时光 ♪"))
        mainHandler.post(tickRunnable)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                ElysiaPetOverlayService.setStudyQuietMode(false)
                stopSelf()
                return START_NOT_STICKY
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        ElysiaPetOverlayService.setStudyQuietMode(false)
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun pollOnce() {
        val now = System.currentTimeMillis()
        val cfg = store.config.value
        var st = store.state.value

        // 1. 定时自习日程自动接管判断
        val inSchedule = cfg.isWithinSchedule()
        if (st.activeBySchedule != inSchedule) {
            store.setScheduleActive(inSchedule)
            st = store.state.value
        }

        // 2. 番茄钟 / 休息阶段到期流转
        if (st.phase == StudyPhase.FOCUSING && st.phaseEndAt > 0L && now >= st.phaseEndAt) {
            onFocusRoundCompleted(st.plannedFocusMinutes, cfg)
            st = store.startBreak(cfg.breakMinutes, now)
            resetAppTracking()
        } else if (st.phase == StudyPhase.BREAK && st.phaseEndAt > 0L && now >= st.phaseEndAt) {
            st = store.stopSession()
            sendSmsStyleBanner(
                title = "爱莉希雅 · 课间休息结束 ♪",
                body = "休息时间到啦～要不要再和爱莉开启下一轮专注呢？",
                notifId = NOTIF_PHASE,
            )
            resetAppTracking()
        }

        // 若既不在番茄/休息中，也未开启定时日程，则优雅退出前台服务省电
        if (st.phase == StudyPhase.IDLE && !cfg.scheduleEnabled) {
            ElysiaPetOverlayService.setStudyQuietMode(false)
            stopSelf()
            return
        }

        val supervising = st.isSupervising
        ElysiaPetOverlayService.setStudyQuietMode(supervising && cfg.linkPetAndMemory)

        // 更新常驻通知文本
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        val statusText = when {
            st.phase == StudyPhase.FOCUSING -> {
                val rem = st.remainingSeconds(now)
                "专注监督中 · 剩余 %02d:%02d（已拦分心 %d 次）".format(rem / 60, rem % 60, st.todayInterceptCount)
            }
            st.phase == StudyPhase.BREAK -> {
                val rem = st.remainingSeconds(now)
                "课间休息中 · 剩余 %02d:%02d（已放行娱乐软件♪）".format(rem / 60, rem % 60)
            }
            st.activeBySchedule -> "定时自习日程监督中（%02d:%02d - %02d:%02d）".format(
                cfg.scheduleStartHour, cfg.scheduleStartMinute, cfg.scheduleEndHour, cfg.scheduleEndMinute
            )
            else -> "定时自习日程待命中（%02d:%02d 自动开启）".format(cfg.scheduleStartHour, cfg.scheduleStartMinute)
        }
        nm.notify(NOTIF_ONGOING, buildOngoingNotification(statusText))

        if (!supervising || !hasUsageStatsPermission(this)) {
            resetAppTracking()
            return
        }

        // 3. 检测当前前台应用
        val fgPkg = queryForegroundPackage(now) ?: return
        if (isAlwaysAllowedSystemPkg(fgPkg) || fgPkg == packageName) {
            resetAppTracking()
            return
        }

        // 3A. 黑名单：点击即刻切回爱莉并弹出催学拦截页
        if (fgPkg in cfg.blockedPackages) {
            if (now - lastInterceptLaunchAt > 2200L) {
                lastInterceptLaunchAt = now
                store.recordIntercept()
                if (cfg.linkPetAndMemory) {
                    ElysiaPetOverlayService.notifyAppEvent(this, PetTrigger.STUDY_CAUGHT)
                }
                launchBlocker(fgPkg, resolveAppName(fgPkg), isOverstay = false)
            }
            return
        }

        // 3B. 学习白名单：停留再久都不打扰
        if (fgPkg in cfg.whitelistPackages) {
            resetAppTracking()
            return
        }

        // 3C. 普通应用：统计连续停留时间，超时发送「爱莉仿短信」高优先级顶部横幅通知
        if (fgPkg != trackedPkg) {
            trackedPkg = fgPkg
            trackedSince = now
            overstaySmsSentForSession = false
        } else {
            val stayedMin = ((now - trackedSince) / 60_000L).toInt()
            val limit = cfg.sameAppLimitMinutes
            if (!overstaySmsSentForSession && stayedMin >= limit) {
                overstaySmsSentForSession = true
                val appName = resolveAppName(fgPkg)
                val tpl = StudyStore.OVERSTAY_SMS_QUOTES[Random.nextInt(StudyStore.OVERSTAY_SMS_QUOTES.size)]
                sendSmsStyleBanner(
                    title = "爱莉希雅 · 督学短信",
                    body = tpl.format(appName, stayedMin),
                    notifId = NOTIF_SMS_REMIND,
                )
            } else if (cfg.overstayAutoBlock && overstaySmsSentForSession && stayedMin >= limit + 5) {
                if (now - lastInterceptLaunchAt > 15_000L) {
                    lastInterceptLaunchAt = now
                    store.recordIntercept()
                    launchBlocker(fgPkg, resolveAppName(fgPkg), isOverstay = true)
                }
            }
        }
    }

    private fun onFocusRoundCompleted(minutes: Int, cfg: StudyConfig) {
        val updated = store.recordFocusCompleted(minutes)
        sendSmsStyleBanner(
            title = "爱莉希雅 · 专注达成 ♪",
            body = "太棒啦！你完成了 $minutes 分钟专注（今日累计 ${updated.todayFocusMinutes} 分钟，连续打卡 ${updated.streakDays} 天），休息一下吧♪",
            notifId = NOTIF_PHASE,
        )
        if (cfg.linkPetAndMemory) {
            val affBonus = when {
                minutes >= 45 -> 25
                minutes >= 25 -> 10
                else -> 5
            }
            app.container.petStore.applyInteraction(affectionDelta = affBonus, moodDelta = 15)
            ElysiaPetOverlayService.notifyAppEvent(this, PetTrigger.STUDY_COMPLETE)

            // 同步今日学习成果到长期记忆（记忆花笺），下次聊天时爱莉能自然夸奖用户
            scope.launch {
                runCatching {
                    val now = System.currentTimeMillis()
                    val today = LocalDate.now().toString()
                    app.container.db.factDao().insert(
                        FactEntity(
                            subject = "用户",
                            predicate = "学习打卡($today)",
                            objectText = "今日在乐土自习室累计专注 ${updated.todayFocusMinutes} 分钟，连续打卡 ${updated.streakDays} 天",
                            confidence = 0.95,
                            firstSeenAt = now,
                            lastConfirmedAt = now,
                            notes = "乐土自习室自动同步",
                        )
                    )
                }
            }
        }
    }

    private fun launchBlocker(pkg: String, appName: String, isOverstay: Boolean) {
        val quote = StudyStore.URGE_QUOTES[Random.nextInt(StudyStore.URGE_QUOTES.size)]
        val intent = Intent(this, StudyBlockerActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(StudyBlockerActivity.EXTRA_APP_NAME, appName)
            putExtra(StudyBlockerActivity.EXTRA_PKG, pkg)
            putExtra(StudyBlockerActivity.EXTRA_QUOTE, quote)
            putExtra(StudyBlockerActivity.EXTRA_OVERSTAY, isOverstay)
        }
        runCatching { startActivity(intent) }
    }

    private fun queryForegroundPackage(now: Long): String? {
        val usm = getSystemService(USAGE_STATS_SERVICE) as UsageStatsManager
        val events = usm.queryEvents(now - 10_000L, now)
        val ev = UsageEvents.Event()
        var latestPkg: String? = null
        var latestTs = 0L
        while (events.hasNextEvent()) {
            events.getNextEvent(ev)
            if (ev.eventType == UsageEvents.Event.ACTIVITY_RESUMED && ev.timeStamp >= latestTs) {
                latestTs = ev.timeStamp
                latestPkg = ev.packageName
            }
        }
        return latestPkg
    }

    private fun isAlwaysAllowedSystemPkg(pkg: String): Boolean {
        val lower = pkg.lowercase()
        return lower.contains("launcher") ||
            lower.contains("systemui") ||
            lower.contains("dialer") ||
            lower.contains("incallui") ||
            lower.contains("telecom") ||
            lower.contains("mms") ||
            lower.contains("messaging") ||
            lower.contains("inputmethod") ||
            lower == "android"
    }

    private fun resolveAppName(pkg: String): String = runCatching {
        val ai = packageManager.getApplicationInfo(pkg, 0)
        packageManager.getApplicationLabel(ai).toString()
    }.getOrDefault(pkg)

    private fun resetAppTracking() {
        trackedPkg = null
        trackedSince = 0L
        overstaySmsSentForSession = false
    }

    private fun ensureChannels() {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CH_ONGOING, "乐土自习室监督中", NotificationManager.IMPORTANCE_LOW).apply {
                setShowBadge(false)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_SMS_ALERT, "爱莉督学仿短信提醒", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "同应用停留超时或专注达成时，以短信横幅形式顶部提醒"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 180, 120, 180)
            }
        )
    }

    private fun buildOngoingNotification(text: String): Notification {
        val openPi = PendingIntent.getActivity(
            this,
            10,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CH_ONGOING)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("乐土自习室 ♪")
            .setContentText(text)
            .setOngoing(true)
            .setContentIntent(openPi)
            .build()
    }

    private fun sendSmsStyleBanner(title: String, body: String, notifId: Int) {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        val openPi = PendingIntent.getActivity(
            this,
            notifId,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notif = NotificationCompat.Builder(this, CH_SMS_ALERT)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .setContentIntent(openPi)
            .build()
        nm.notify(notifId, notif)
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ONGOING, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ONGOING, notification)
        }
    }

    companion object {
        private const val CH_ONGOING = "elysia_study_ongoing"
        private const val CH_SMS_ALERT = "elysia_study_sms_alert"
        private const val NOTIF_ONGOING = 4201
        private const val NOTIF_SMS_REMIND = 4202
        private const val NOTIF_PHASE = 4203
        private const val ACTION_STOP = "io.github.devoteeofelysia.study.STOP"

        fun hasUsageStatsPermission(context: Context): Boolean {
            val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
            val mode = appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName,
            )
            return mode == AppOpsManager.MODE_ALLOWED
        }

        fun syncRunning(context: Context) {
            val appCtx = context.applicationContext as? CompanionApp ?: return
            val store = appCtx.container.studyStore
            val cfg = store.config.value
            scheduleNextAlarm(appCtx, cfg)
            val needRun = store.state.value.phase != StudyPhase.IDLE || cfg.scheduleEnabled
            if (needRun) {
                runCatching { appCtx.startForegroundService(Intent(appCtx, StudyMonitorService::class.java)) }
            } else {
                appCtx.stopService(Intent(appCtx, StudyMonitorService::class.java))
            }
        }

        fun scheduleNextAlarm(context: Context, cfg: StudyConfig) {
            val intent = ExactAlarmScheduler.buildReceiverIntent(
                context,
                ExactAlarmScheduler.KIND_STUDY_SCHEDULE,
            )
            if (!cfg.scheduleEnabled) {
                ExactAlarmScheduler.cancel(context, ExactAlarmScheduler.REQ_STUDY_SCHEDULE, intent)
                return
            }
            val now = LocalDateTime.now()
            var target = now.toLocalDate().atTime(cfg.scheduleStartHour.coerceIn(0, 23), cfg.scheduleStartMinute.coerceIn(0, 59))
            if (!target.isAfter(now)) target = target.plusDays(1)
            val triggerAt = target.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            ExactAlarmScheduler.scheduleExactIdle(
                context,
                ExactAlarmScheduler.REQ_STUDY_SCHEDULE,
                triggerAt,
                intent,
            )
        }
    }
}
