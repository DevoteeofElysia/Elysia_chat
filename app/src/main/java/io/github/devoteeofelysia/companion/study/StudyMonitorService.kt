package io.github.devoteeofelysia.companion.study

import android.app.AppOpsManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import androidx.core.app.NotificationCompat
import io.github.devoteeofelysia.companion.CompanionApp
import io.github.devoteeofelysia.companion.MainActivity
import io.github.devoteeofelysia.companion.R
import io.github.devoteeofelysia.companion.campus.AlertMode
import io.github.devoteeofelysia.companion.data.db.FactEntity
import io.github.devoteeofelysia.companion.exact.ExactAlarmScheduler
import io.github.devoteeofelysia.companion.pet.ElysiaPetOverlayService
import io.github.devoteeofelysia.companion.pet.PetTrigger
import io.github.devoteeofelysia.companion.widget.EternalWidgetProvider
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
 * 乐土自习室长后台高可靠监督服务（Eternal v1.8.0 彻底加固版）：
 * 1. 使用增量 ForegroundTracker + 宽窗口兜底，彻底解决单应用持续停留超 10 秒后 UsageEvents 返回空导致的漏检；
 * 2. 监听锁屏/亮屏/解锁广播，锁屏省电暂停计时、亮屏瞬间恢复检测；
 * 3. 每 2 分钟注册 AlarmManager 守护心跳 + onTaskRemoved 自动拉起，彻底避免长后台或划掉卡片后监控失效；
 * 4. 兼容 Android 14+ 后台弹窗限制（BAL），同时提供高优先级全屏通知兜底，并遵循全局「会议静谧模式」。
 */
class StudyMonitorService : Service() {

    private lateinit var store: StudyStore
    private lateinit var app: CompanionApp
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val tracker = ForegroundTracker()

    private var lastInterceptLaunchAt = 0L
    private var lastOngoingText: String = ""
    private var lastOngoingNotifyAt: Long = 0L
    private var lastUsageQueryMs: Long = 0L
    private var screenReceiverRegistered = false

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    tracker.onScreenOff()
                }
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> {
                    // 亮屏/解锁瞬间立刻检测，不等下个心跳
                    mainHandler.removeCallbacks(tickRunnable)
                    mainHandler.post(tickRunnable)
                }
            }
        }
    }

    private val tickRunnable = object : Runnable {
        override fun run() {
            val delayMs = pollOnce()
            if (delayMs > 0L) {
                mainHandler.postDelayed(this, delayMs)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        app = application as CompanionApp
        store = app.container.studyStore
        ensureChannels()
        startForegroundCompat(buildOngoingNotification("爱莉正在为你守护专注时光 ♪"))
        registerScreenReceiver()
        scheduleWatchdog(this)
        mainHandler.post(tickRunnable)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                cancelWatchdog(this)
                ElysiaPetOverlayService.setStudyQuietMode(false)
                stopSelf()
                return START_NOT_STICKY
            }
        }
        // 被看门狗心跳唤醒时，立刻重建轮询链（防止 Doze 冻结 Handler）
        mainHandler.removeCallbacks(tickRunnable)
        mainHandler.post(tickRunnable)
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        val needRun = store.state.value.phase != StudyPhase.IDLE || store.config.value.scheduleEnabled
        if (needRun) {
            // 用户从多任务划掉卡片后，通过 AlarmManager 1.5 秒内自动拉起监督服务
            val intent = ExactAlarmScheduler.buildReceiverIntent(this, ExactAlarmScheduler.KIND_STUDY_WATCHDOG)
            ExactAlarmScheduler.scheduleExactIdle(
                this,
                ExactAlarmScheduler.REQ_STUDY_WATCHDOG,
                System.currentTimeMillis() + 1_500L,
                intent,
            )
        }
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        unregisterScreenReceiver()
        ElysiaPetOverlayService.setStudyQuietMode(false)
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    /** 返回下次轮询延迟毫秒数；返回 -1 表示服务已优雅退出。 */
    private fun pollOnce(): Long {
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
            tracker.reset()
        } else if (st.phase == StudyPhase.BREAK && st.phaseEndAt > 0L && now >= st.phaseEndAt) {
            st = store.stopSession()
            sendSmsStyleBanner(
                title = "爱莉希雅 · 课间休息结束 ♪",
                body = "休息时间到啦，要不要再和爱莉开启下一轮专注呢？",
                notifId = NOTIF_PHASE,
            )
            tracker.reset()
        }

        // 若既不在番茄/休息中，也未开启定时日程，则取消看门狗并优雅退出省电
        if (st.phase == StudyPhase.IDLE && !cfg.scheduleEnabled) {
            cancelWatchdog(this)
            ElysiaPetOverlayService.setStudyQuietMode(false)
            stopSelf()
            return -1L
        }

        val supervising = st.isSupervising
        ElysiaPetOverlayService.setStudyQuietMode(supervising && cfg.linkPetAndMemory)

        // 节流更新常驻通知（避免 Android 14+ 每秒 notify 触发系统限流）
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
        val shouldNotify = statusText != lastOngoingText && (now - lastOngoingNotifyAt >= 5_000L || lastOngoingNotifyAt == 0L)
        if (shouldNotify) {
            lastOngoingText = statusText
            lastOngoingNotifyAt = now
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(NOTIF_ONGOING, buildOngoingNotification(statusText))
        }

        // 锁屏时省电降频，不误计停留时长
        val pm = getSystemService(POWER_SERVICE) as? PowerManager
        if (pm != null && !pm.isInteractive) {
            tracker.onScreenOff()
            return 8_000L
        }

        if (!supervising || !hasUsageStatsPermission(this)) {
            tracker.reset()
            return 2_500L
        }

        // 3. 高可靠前台应用检测（增量 UsageEvents + 宽窗口兜底）
        val events = queryUsageEventsIncremental(now)
        val fallback = if (tracker.activePackage == null && events.isEmpty()) {
            queryFallbackRecentPackage(now)
        } else null
        val fgPkg = tracker.updateForeground(events, fallback, now)

        val verdict = tracker.evaluate(
            pkg = fgPkg,
            selfPackage = packageName,
            isSystemAllowed = fgPkg != null && isAlwaysAllowedSystemPkg(fgPkg),
            blockedPackages = cfg.blockedPackages,
            whitelistPackages = cfg.whitelistPackages,
            sameAppLimitMinutes = cfg.sameAppLimitMinutes,
            overstayAutoBlock = cfg.overstayAutoBlock,
            nowMs = now,
        )

        when (verdict.verdict) {
            TrackVerdict.BLOCK_BLACKLIST -> {
                val pkg = verdict.activePackage ?: return 1_200L
                if (now - lastInterceptLaunchAt > 2_200L) {
                    lastInterceptLaunchAt = now
                    store.recordIntercept()
                    if (cfg.linkPetAndMemory) {
                        ElysiaPetOverlayService.notifyAppEvent(this, PetTrigger.STUDY_CAUGHT)
                    }
                    launchBlocker(pkg, resolveAppName(pkg), isOverstay = false)
                }
            }
            TrackVerdict.SEND_OVERSTAY_SMS -> {
                val pkg = verdict.activePackage ?: return 1_200L
                val appName = resolveAppName(pkg)
                val tpl = StudyStore.OVERSTAY_SMS_QUOTES[Random.nextInt(StudyStore.OVERSTAY_SMS_QUOTES.size)]
                sendSmsStyleBanner(
                    title = "爱莉希雅 · 督学提醒 ♪",
                    body = tpl.format(appName, verdict.stayedMinutes),
                    notifId = NOTIF_SMS_REMIND,
                )
            }
            TrackVerdict.BLOCK_OVERSTAY -> {
                val pkg = verdict.activePackage ?: return 1_200L
                if (now - lastInterceptLaunchAt > 15_000L) {
                    lastInterceptLaunchAt = now
                    store.recordIntercept()
                    launchBlocker(pkg, resolveAppName(pkg), isOverstay = true)
                }
            }
            TrackVerdict.NONE -> Unit
        }
        return 1_200L
    }

    private fun onFocusRoundCompleted(minutes: Int, cfg: StudyConfig) {
        val updated = store.recordFocusCompleted(minutes)
        EternalWidgetProvider.refreshAll(this)
        sendSmsStyleBanner(
            title = "爱莉希雅 · 专注达成 ♪",
            body = "做得真漂亮！你完成了 $minutes 分钟专注（今日累计 ${updated.todayFocusMinutes} 分钟，连续打卡 ${updated.streakDays} 天），好好休息一下吧♪",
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
        val launched = runCatching { startActivity(intent) }.isSuccess

        // Android 14+ 后台拉起拦截页受限时（例如未授悬浮窗权限），用高优先级全屏横幅兜底确保必达
        if (!launched || !Settings.canDrawOverlays(this)) {
            val pi = PendingIntent.getActivity(
                this,
                NOTIF_INTERCEPT,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            val silent = app.container.alertPolicy.policy.value.meetingSilentMode
            val ch = if (silent) CH_SMS_SILENT else CH_SMS_ALERT
            val notif = NotificationCompat.Builder(this, ch)
                .setSmallIcon(R.drawable.ic_stat_elysia)
                .setContentTitle("乐土自习室 · 发现「$appName」♪")
                .setContentText(quote)
                .setStyle(NotificationCompat.BigTextStyle().bigText(quote))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setSilent(silent)
                .setAutoCancel(true)
                .setContentIntent(pi)
                .setFullScreenIntent(pi, true)
                .build()
            nm.notify(NOTIF_INTERCEPT, notif)
        }
    }

    private fun queryUsageEventsIncremental(now: Long): List<UsageEventSample> {
        val usm = getSystemService(USAGE_STATS_SERVICE) as? UsageStatsManager ?: return emptyList()
        val start = if (lastUsageQueryMs > 0L) {
            (lastUsageQueryMs - 2_000L).coerceAtLeast(now - 180_000L)
        } else {
            now - 180_000L
        }
        lastUsageQueryMs = now
        val events = runCatching { usm.queryEvents(start, now) }.getOrNull() ?: return emptyList()
        val ev = UsageEvents.Event()
        val list = ArrayList<UsageEventSample>(16)
        while (events.hasNextEvent()) {
            events.getNextEvent(ev)
            val pkg = ev.packageName ?: continue
            val isResumed = ev.eventType == UsageEvents.Event.ACTIVITY_RESUMED
            val isPausedOrStopped = ev.eventType == UsageEvents.Event.ACTIVITY_PAUSED ||
                ev.eventType == UsageEvents.Event.ACTIVITY_STOPPED
            if (isResumed || isPausedOrStopped) {
                list += UsageEventSample(
                    packageName = pkg,
                    isResumed = isResumed,
                    isPausedOrStopped = isPausedOrStopped,
                    timestamp = ev.timeStamp,
                )
            }
        }
        return list
    }

    /** 冷启动或长后台恢复后若近期无新切页事件，则从 UsageStats 宽窗口反推当前活跃应用。 */
    private fun queryFallbackRecentPackage(now: Long): String? {
        val usm = getSystemService(USAGE_STATS_SERVICE) as? UsageStatsManager ?: return null
        val stats = runCatching {
            usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, now - 600_000L, now)
        }.getOrNull() ?: return null
        return stats
            .filter { it.lastTimeUsed >= now - 600_000L && !it.packageName.isNullOrBlank() }
            .maxByOrNull { it.lastTimeUsed }
            ?.packageName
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
            lower.contains("permissioncontroller") ||
            lower == "android"
    }

    private fun resolveAppName(pkg: String): String = runCatching {
        val ai = packageManager.getApplicationInfo(pkg, 0)
        packageManager.getApplicationLabel(ai).toString()
    }.getOrDefault(pkg)

    private fun registerScreenReceiver() {
        if (screenReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        runCatching {
            registerReceiver(screenReceiver, filter, RECEIVER_NOT_EXPORTED)
            screenReceiverRegistered = true
        }
    }

    private fun unregisterScreenReceiver() {
        if (!screenReceiverRegistered) return
        runCatching { unregisterReceiver(screenReceiver) }
        screenReceiverRegistered = false
    }

    private fun ensureChannels() {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CH_ONGOING, "乐土自习室监督中", NotificationManager.IMPORTANCE_LOW).apply {
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_SMS_ALERT, "爱莉督学仿短信提醒", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "同应用停留超时或专注达成时，以横幅形式顶部提醒（仅轻震动）"
                setSound(null, null)
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 160, 110, 160)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_SMS_SILENT, "爱莉督学提醒（静默）", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "会议/上课静谧模式下的无声督学提示"
                setSound(null, null)
                enableVibration(false)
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
            .setSmallIcon(R.drawable.ic_stat_elysia)
            .setContentTitle("乐土自习室 ♪")
            .setContentText(text)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openPi)
            .build()
    }

    private fun sendSmsStyleBanner(title: String, body: String, notifId: Int) {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        val silent = app.container.alertPolicy.policy.value.meetingSilentMode
        val openPi = PendingIntent.getActivity(
            this,
            notifId,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notif = NotificationCompat.Builder(this, if (silent) CH_SMS_SILENT else CH_SMS_ALERT)
            .setSmallIcon(R.drawable.ic_stat_elysia)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(if (silent) NotificationCompat.PRIORITY_DEFAULT else NotificationCompat.PRIORITY_HIGH)
            .setSilent(silent)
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
        private const val CH_SMS_ALERT = "elysia_study_sms_v2"
        private const val CH_SMS_SILENT = "elysia_study_sms_silent"
        private const val NOTIF_ONGOING = 4201
        private const val NOTIF_SMS_REMIND = 4202
        private const val NOTIF_PHASE = 4203
        private const val NOTIF_INTERCEPT = 4204
        private const val ACTION_STOP = "io.github.devoteeofelysia.study.STOP"
        private const val WATCHDOG_INTERVAL_MS = 120_000L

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
                scheduleWatchdog(appCtx)
                runCatching { appCtx.startForegroundService(Intent(appCtx, StudyMonitorService::class.java)) }
            } else {
                cancelWatchdog(appCtx)
                appCtx.stopService(Intent(appCtx, StudyMonitorService::class.java))
            }
        }

        fun scheduleWatchdog(context: Context) {
            val intent = ExactAlarmScheduler.buildReceiverIntent(
                context,
                ExactAlarmScheduler.KIND_STUDY_WATCHDOG,
            )
            ExactAlarmScheduler.scheduleExactIdle(
                context,
                ExactAlarmScheduler.REQ_STUDY_WATCHDOG,
                System.currentTimeMillis() + WATCHDOG_INTERVAL_MS,
                intent,
            )
        }

        fun cancelWatchdog(context: Context) {
            val intent = ExactAlarmScheduler.buildReceiverIntent(
                context,
                ExactAlarmScheduler.KIND_STUDY_WATCHDOG,
            )
            ExactAlarmScheduler.cancel(context, ExactAlarmScheduler.REQ_STUDY_WATCHDOG, intent)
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
