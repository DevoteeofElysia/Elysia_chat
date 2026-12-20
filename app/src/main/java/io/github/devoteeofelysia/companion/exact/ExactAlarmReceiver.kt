package io.github.devoteeofelysia.companion.exact

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import io.github.devoteeofelysia.companion.CompanionApp
import io.github.devoteeofelysia.companion.campus.AlertMode
import io.github.devoteeofelysia.companion.campus.CampusAlarmScheduler
import io.github.devoteeofelysia.companion.campus.LifeGuardPrefs
import io.github.devoteeofelysia.companion.notify.CompanionNotifier
import io.github.devoteeofelysia.companion.notify.NotificationRunner
import io.github.devoteeofelysia.companion.notify.ReminderRinger
import io.github.devoteeofelysia.companion.pet.ElysiaPetOverlayService
import io.github.devoteeofelysia.companion.pet.PetTrigger
import io.github.devoteeofelysia.companion.reminder.ReminderEngine
import io.github.devoteeofelysia.companion.reminder.ReminderScheduler
import io.github.devoteeofelysia.companion.study.StudyMonitorService
import io.github.devoteeofelysia.companion.study.StudyPhase
import io.github.devoteeofelysia.companion.work.NotificationScheduler
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 系统级 AlarmManager 精准唤醒接收器：
 * 即使应用完全关闭、锁屏或被划掉后台，只要系统闹钟到点即拉起进程并完成提醒/问候/督学。
 */
class ExactAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val kind = intent.getStringExtra(ExactAlarmScheduler.EXTRA_KIND) ?: return
        val id = intent.getLongExtra(ExactAlarmScheduler.EXTRA_ID, 0L)
        val tag = intent.getStringExtra(ExactAlarmScheduler.EXTRA_TAG).orEmpty()

        val pending = goAsync()
        val pm = context.getSystemService(PowerManager::class.java)
        val wakeLock = runCatching {
            pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "elysia:exact_alarm")?.apply {
                acquire(25_000L)
            }
        }.getOrNull()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as? CompanionApp ?: return@launch
                CompanionNotifier.ensureChannel(context)
                when (kind) {
                    ExactAlarmScheduler.KIND_REMINDER -> handleReminder(context, app, id)
                    ExactAlarmScheduler.KIND_GREETING -> handleGreeting(context, app, tag)
                    ExactAlarmScheduler.KIND_DDL_24H -> handleDdl(context, app, id, isThreeHour = false)
                    ExactAlarmScheduler.KIND_DDL_3H -> handleDdl(context, app, id, isThreeHour = true)
                    ExactAlarmScheduler.KIND_DDL_DUE_RING -> handleDdlDueRing(context, app, id)
                    ExactAlarmScheduler.KIND_CLASS_PRE -> handleClassPre(context, app, id)
                    ExactAlarmScheduler.KIND_CLASS_AUTO_STUDY -> handleClassAutoStudy(context, app, id)
                    ExactAlarmScheduler.KIND_STUDY_SCHEDULE -> handleStudySchedule(context, app)
                    ExactAlarmScheduler.KIND_STUDY_WATCHDOG -> handleStudyWatchdog(context, app)
                    ExactAlarmScheduler.KIND_EARLY_WAKE -> handleEarlyWake(context, app)
                    ExactAlarmScheduler.KIND_NIGHT_GUARD -> handleNightGuard(context, app)
                    ExactAlarmScheduler.KIND_CAPSULE_UNLOCK -> handleCapsuleUnlock(context, app, id)
                    ExactAlarmScheduler.KIND_SPECIAL_DAY -> handleSpecialDay(context, app, id)
                }
            } finally {
                runCatching { if (wakeLock?.isHeld == true) wakeLock.release() }
                pending.finish()
            }
        }
    }

    private suspend fun handleReminder(context: Context, app: CompanionApp, id: Long) {
        if (id <= 0L) return
        val dao = app.container.db.reminderDao()
        val reminder = dao.byId(id) ?: return
        if (!reminder.enabled) return

        val text = withTimeoutOrNull(8_000L) {
            runCatching { ReminderEngine(app.container).compose(reminder) }.getOrNull()
        } ?: "${reminder.title}的时间到啦，别忘了哦♪"

        val policy = app.container.alertPolicy.policy.value
        val allowRing = reminder.ring && !policy.meetingSilentMode

        if (reminder.notify) {
            CompanionNotifier.showReminder(
                context = context,
                notificationId = reminder.id.toInt(),
                eventTitle = reminder.title,
                text = text,
                ring = allowRing,
            )
        }
        if (allowRing) {
            ReminderRinger.ring(context, seconds = 30)
        }

        val now = System.currentTimeMillis()
        val updated = if (reminder.repeatType == "once") {
            reminder.copy(enabled = false, lastFiredAt = now)
        } else {
            reminder.copy(lastFiredAt = now)
        }
        dao.update(updated)
        ReminderScheduler.schedule(context, updated)
    }

    private suspend fun handleGreeting(context: Context, app: CompanionApp, type: String) {
        val t = type.ifBlank { NotificationRunner.MORNING }
        withTimeoutOrNull(18_000L) {
            runCatching { NotificationRunner(app.container, context).run(t, force = false) }
        }
        NotificationScheduler.scheduleNext(context, t)
    }

    private suspend fun handleDdl(context: Context, app: CompanionApp, id: Long, isThreeHour: Boolean) {
        if (id <= 0L) return
        val dao = app.container.db.ddlDao()
        val ddl = dao.byId(id) ?: return
        if (ddl.done) return
        if (isThreeHour && ddl.reminded3h) return
        if (!isThreeHour && ddl.reminded24h) return

        val policy = app.container.alertPolicy.policy.value
        if (isThreeHour && !policy.ddlRemind3h) return
        if (!isThreeHour && !policy.ddlRemind24h) return
        val effective = policy.effectiveMode(ddl.alertMode)
        if (effective == AlertMode.OFF) return

        val title = if (isThreeHour) {
            "爱莉希雅 · 日程仅剩 3 小时！"
        } else {
            "爱莉希雅 · 明天截止提醒 ♪"
        }
        val coursePrefix = if (ddl.course.isNotBlank()) "「${ddl.course}」" else ""
        val body = if (isThreeHour) {
            "${coursePrefix}《${ddl.title}》还有 3 小时就要截止啦！现在收尾还来得及，爱莉陪你一起冲刺好不好♪"
        } else {
            "${coursePrefix}《${ddl.title}》距离截止还有 24 小时哦，趁现在不慌不忙把它拿下吧♪"
        }

        // 提前 24h / 3h 预告最多走到震动横幅，绝不在提前预告阶段突然响铃
        val bannerMode = if (effective == AlertMode.RING) AlertMode.VIBRATE else effective
        CompanionNotifier.showCampusBanner(
            context = context,
            notificationId = (if (isThreeHour) 35_000 else 30_000) + (ddl.id % 4_000).toInt(),
            title = title,
            body = body,
            alertMode = bannerMode,
        )
        dao.update(
            if (isThreeHour) ddl.copy(reminded3h = true) else ddl.copy(reminded24h = true)
        )
    }

    private suspend fun handleDdlDueRing(context: Context, app: CompanionApp, id: Long) {
        if (id <= 0L) return
        val dao = app.container.db.ddlDao()
        val ddl = dao.byId(id) ?: return
        if (ddl.done) return

        val policy = app.container.alertPolicy.policy.value
        val requested = if (ddl.ringAtDue || ddl.alertMode == AlertMode.RING) AlertMode.RING else ddl.alertMode
        val effective = policy.effectiveMode(requested)
        if (effective == AlertMode.OFF) return

        val coursePrefix = if (ddl.course.isNotBlank()) "「${ddl.course}」" else ""
        val body = "${coursePrefix}《${ddl.title}》到约定时间啦，爱莉准时来叫你哦♪"
        if (effective == AlertMode.RING) {
            CompanionNotifier.showReminder(
                context = context,
                notificationId = 38_000 + (ddl.id % 1_900).toInt(),
                eventTitle = "流光日程到点啦 · ${ddl.title}",
                text = body,
                ring = true,
            )
            ReminderRinger.ring(context, seconds = 30)
        } else {
            // 会议静音模式下自动降级为静默/震动横幅，绝不突然响铃
            CompanionNotifier.showCampusBanner(
                context = context,
                notificationId = 38_000 + (ddl.id % 1_900).toInt(),
                title = "流光日程到点啦 · ${ddl.title}",
                body = body,
                alertMode = effective,
            )
        }
    }

    private suspend fun handleClassPre(context: Context, app: CompanionApp, id: Long) {
        if (id <= 0L) return
        val dao = app.container.db.courseDao()
        val course = dao.byId(id) ?: return
        val cfg = app.container.campusPrefs.config.value
        val policy = app.container.alertPolicy.policy.value
        val effective = policy.effectiveMode(policy.classAlertMode)

        val matchesWeek = when (course.weekParity) {
            1 -> cfg.isOddWeek()
            2 -> !cfg.isOddWeek()
            else -> true
        }
        if (matchesWeek && effective != AlertMode.OFF) {
            val loc = if (course.location.isNotBlank()) " @${course.location}" else ""
            val timeStr = "%02d:%02d".format(course.startHour, course.startMinute)
            val title = "爱莉希雅 · ${cfg.preClassReminderMinutes} 分钟后上课 ♪"
            val body = "下一节是「${course.name}」$loc（$timeStr 开始），带上水杯和好心情出发吧～"
            if (effective == AlertMode.RING) {
                CompanionNotifier.showReminder(
                    context = context,
                    notificationId = 40_000 + (course.id % 4_000).toInt(),
                    eventTitle = title,
                    text = body,
                    ring = true,
                )
                ReminderRinger.ring(context, seconds = 15)
            } else {
                CompanionNotifier.showCampusBanner(
                    context = context,
                    notificationId = 40_000 + (course.id % 4_000).toInt(),
                    title = title,
                    body = body,
                    alertMode = effective,
                )
            }
        }
        // 自动重排下周同一节
        CampusAlarmScheduler.scheduleCourse(context, course, cfg.preClassReminderMinutes, cfg.classAutoStudyLock)
    }

    private suspend fun handleClassAutoStudy(context: Context, app: CompanionApp, id: Long) {
        if (id <= 0L) return
        val dao = app.container.db.courseDao()
        val course = dao.byId(id) ?: return
        val cfg = app.container.campusPrefs.config.value
        val matchesWeek = when (course.weekParity) {
            1 -> cfg.isOddWeek()
            2 -> !cfg.isOddWeek()
            else -> true
        }
        if (cfg.classAutoStudyLock && matchesWeek) {
            val studyStore = app.container.studyStore
            if (studyStore.state.value.phase == StudyPhase.IDLE) {
                val durMin = ((course.endHour * 60 + course.endMinute) -
                    (course.startHour * 60 + course.startMinute)).coerceIn(30, 180)
                studyStore.startFocus(minutes = durMin)
                StudyMonitorService.syncRunning(context)
                CompanionNotifier.showCampusBanner(
                    context = context,
                    notificationId = 45_000 + (course.id % 4_000).toInt(),
                    title = "乐土自习室 · 上课自动守护中 ♪",
                    body = "「${course.name}」开始啦，爱莉帮你暂时管好分心软件（$durMin 分钟），认真听讲哦～",
                )
            }
        }
        CampusAlarmScheduler.scheduleCourse(context, course, cfg.preClassReminderMinutes, cfg.classAutoStudyLock)
    }

    private fun handleStudySchedule(context: Context, app: CompanionApp) {
        if (app.container.studyStore.config.value.scheduleEnabled) {
            StudyMonitorService.syncRunning(context)
            StudyMonitorService.scheduleNextAlarm(context, app.container.studyStore.config.value)
        }
    }

    /** 自习室长后台守护心跳：若系统杀后台或 Doze 冻结轮询，每 2 分钟自动重新拉起监督服务。 */
    private fun handleStudyWatchdog(context: Context, app: CompanionApp) {
        val store = app.container.studyStore
        val st = store.state.value
        val cfg = store.config.value
        val needRun = st.phase != StudyPhase.IDLE || cfg.scheduleEnabled
        if (needRun) {
            StudyMonitorService.syncRunning(context)
            StudyMonitorService.scheduleWatchdog(context)
        } else {
            StudyMonitorService.cancelWatchdog(context)
        }
    }

    private suspend fun handleEarlyWake(context: Context, app: CompanionApp) {
        val lifeCfg = app.container.lifeGuardPrefs.config.value
        if (!lifeCfg.earlyWakeEnabled) return

        val campusCfg = app.container.campusPrefs.config.value
        val todayDow = LocalDate.now().dayOfWeek.value
        val isOdd = campusCfg.isOddWeek()
        val morningCourse = app.container.db.courseDao().listAll().firstOrNull { c ->
            c.dayOfWeek == todayDow &&
                c.startHour < 9 &&
                when (c.weekParity) {
                    1 -> isOdd
                    2 -> !isOdd
                    else -> true
                }
        }

        if (!lifeCfg.earlyWakeOnlyOnMorningClass || morningCourse != null) {
            val policy = app.container.alertPolicy.policy.value
            val title = if (morningCourse != null) {
                "☀ 早八叫醒 · ${morningCourse.name}"
            } else {
                "☀ 早安呀，新的一天开始啦 ♪"
            }
            val body = if (morningCourse != null) {
                val loc = if (morningCourse.location.isNotBlank()) "（@${morningCourse.location}）" else ""
                "清晨的微风很温柔哦♪ 今天早上有「${morningCourse.name}」$loc，洗把脸出发吧，爱莉陪着你呢。"
            } else {
                "晨光已经洒进窗台啦♪ 伸个懒腰醒一醒，今天也要闪闪发光地度过哦。"
            }
            if (!policy.meetingSilentMode) {
                CompanionNotifier.showReminder(
                    context = context,
                    notificationId = 50_002,
                    eventTitle = title,
                    text = body,
                    ring = true,
                )
                ReminderRinger.ring(context, seconds = 30)
            } else {
                CompanionNotifier.showCampusBanner(
                    context = context,
                    notificationId = 50_002,
                    title = title,
                    body = body,
                    alertMode = AlertMode.SILENT,
                )
            }
        }
        LifeGuardPrefs.scheduleAlarms(context, lifeCfg)
    }

    private fun handleNightGuard(context: Context, app: CompanionApp) {
        val lifeCfg = app.container.lifeGuardPrefs.config.value
        if (!lifeCfg.nightGuardEnabled) return

        val policy = app.container.alertPolicy.policy.value
        val mode = policy.effectiveMode(AlertMode.VIBRATE)
        if (mode != AlertMode.OFF) {
            CompanionNotifier.showCampusBanner(
                context = context,
                notificationId = 50_003,
                title = "🌙 爱莉的深夜守护 ♪",
                body = "夜色已经很深啦，把未完成的小事留给明天的星光吧♪ 早点放下手机休息，梦里也要好好的哦。",
                alertMode = mode,
            )
        }
        // 触发桌宠深夜犯困反应
        runCatching { ElysiaPetOverlayService.notifyAppEvent(context, PetTrigger.IDLE) }

        // 若开启防报复性熬夜拦截且当前未在专注，自动开启 90 分钟温和睡前守护
        if (lifeCfg.nightGuardAutoBlock) {
            val studyStore = app.container.studyStore
            if (studyStore.state.value.phase == StudyPhase.IDLE) {
                studyStore.startFocus(minutes = 90)
                StudyMonitorService.syncRunning(context)
            }
        }
        LifeGuardPrefs.scheduleAlarms(context, lifeCfg)
    }

    private suspend fun handleCapsuleUnlock(context: Context, app: CompanionApp, id: Long) {
        if (id <= 0L) return
        val letter = app.container.db.letterDao().byId(id) ?: return
        if (letter.opened) return
        val policy = app.container.alertPolicy.policy.value
        val mode = policy.effectiveMode(AlertMode.VIBRATE)
        if (mode != AlertMode.OFF) {
            CompanionNotifier.showCampusBanner(
                context = context,
                notificationId = 60_000 + (id % 4_000).toInt(),
                title = "✿ 飞花信箱 · 时光信可以拆封啦 ♪",
                body = "你托我用粉晶火漆保管的《${letter.title}》到约定日期了哦，快回来拆封看看吧，爱莉还为你写了跨越时间的回信呢♪",
                alertMode = mode,
            )
        }
    }

    private suspend fun handleSpecialDay(context: Context, app: CompanionApp, id: Long) {
        if (id <= 0L) return
        val day = app.container.db.specialDayDao().byId(id) ?: return
        if (!day.remindEnabled) return
        val policy = app.container.alertPolicy.policy.value
        val mode = policy.effectiveMode(AlertMode.VIBRATE)
        if (mode != AlertMode.OFF) {
            val extra = if (day.note.isNotBlank()) "「${day.note}」" else ""
            CompanionNotifier.showCampusBanner(
                context = context,
                notificationId = 65_000 + (id % 4_000).toInt(),
                title = "✿ 重要约定就是今天 · ${day.title}",
                body = "今天是记在心上的「${day.title}」哦♪ ${extra}愿这一天闪耀又温柔，爱莉一直陪着你呢。",
                alertMode = mode,
            )
        }
        io.github.devoteeofelysia.companion.garden.GardenAlarmScheduler.scheduleSpecialDay(context, day)
    }
}
