package io.github.devoteeofelysia.companion

import android.app.Application
import io.github.devoteeofelysia.companion.campus.CampusAlarmScheduler
import io.github.devoteeofelysia.companion.campus.LifeGuardPrefs
import io.github.devoteeofelysia.companion.notify.CompanionNotifier
import io.github.devoteeofelysia.companion.reminder.ReminderScheduler
import io.github.devoteeofelysia.companion.stealth.DormStealthManager
import io.github.devoteeofelysia.companion.study.StudyMonitorService
import io.github.devoteeofelysia.companion.widget.EternalWidgetProvider
import io.github.devoteeofelysia.companion.work.CleanupScheduler
import io.github.devoteeofelysia.companion.work.NotificationScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class CompanionApp : Application() {

    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        CompanionNotifier.ensureChannel(this)
        DormStealthManager.syncNotification(this)
        EternalWidgetProvider.refreshAll(this)
        NotificationScheduler.ensureScheduled(this)
        CleanupScheduler.ensureScheduled(this)
        LifeGuardPrefs.scheduleAlarms(this, container.lifeGuardPrefs.config.value)
        // 启动时先清一遍过期原文，避免 UI 读到已过期的消息；顺手补一次当天日记
        appScope.launch {
            container.chatRepository.purgeExpired()
            runCatching { container.diaryEngine.generateAuto() }
        }
        appScope.launch {
            runCatching { ReminderScheduler.rescheduleAll(this@CompanionApp, container.db.reminderDao()) }
            runCatching {
                CampusAlarmScheduler.rescheduleAll(
                    this@CompanionApp,
                    container.db.ddlDao(),
                    container.db.courseDao(),
                    container.campusPrefs,
                )
            }
            runCatching { StudyMonitorService.scheduleNextAlarm(this@CompanionApp, container.studyStore.config.value) }
            runCatching {
                io.github.devoteeofelysia.companion.garden.GardenAlarmScheduler.rescheduleAll(
                    this@CompanionApp,
                    container.db.letterDao(),
                    container.db.specialDayDao(),
                )
            }
        }
    }
}
