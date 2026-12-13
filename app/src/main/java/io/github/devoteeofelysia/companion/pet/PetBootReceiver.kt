package io.github.devoteeofelysia.companion.pet

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings
import io.github.devoteeofelysia.companion.CompanionApp
import io.github.devoteeofelysia.companion.study.StudyMonitorService

/** 手机开机完成后，自动恢复开启了自启的爱莉桌宠与定时自习日程监测。 */
class PetBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val app = context.applicationContext as? CompanionApp ?: return
        val cfg = app.container.petStore.config.value
        if (cfg.enabled && cfg.bootAutoStart && Settings.canDrawOverlays(context)) {
            ElysiaPetOverlayService.syncRunningState(context, true)
        }
        if (app.container.studyStore.config.value.scheduleEnabled) {
            StudyMonitorService.syncRunning(context)
        }
    }
}
