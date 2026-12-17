package io.github.devoteeofelysia.companion.stealth

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import io.github.devoteeofelysia.companion.CompanionApp
import io.github.devoteeofelysia.companion.MainActivity
import io.github.devoteeofelysia.companion.R
import io.github.devoteeofelysia.companion.notify.CompanionNotifier
import io.github.devoteeofelysia.companion.notify.ReminderRinger
import io.github.devoteeofelysia.companion.pet.ElysiaPetOverlayService

/**
 * 下拉通知栏「☾ 宿舍一键静谧」快捷控制：
 * 一键立刻停播一切语音与响铃、隐藏悬浮桌宠并开启全局会议/上课静谧模式；再点一下即可原样恢复。
 */
object DormStealthManager {

    const val ACTION_TOGGLE_STEALTH = "io.github.devoteeofelysia.stealth.TOGGLE"
    private const val CHANNEL_ID = "eternal_quick_control"
    private const val NOTIF_ID = 4901

    fun syncNotification(context: Context) {
        val app = context.applicationContext as? CompanionApp ?: return
        val cfg = app.container.lifeGuardPrefs.config.value
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (!cfg.stealthBarEnabled || !CompanionNotifier.hasPermission(context)) {
            nm.cancel(NOTIF_ID)
            return
        }

        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Eternal 快捷控制栏", NotificationManager.IMPORTANCE_LOW).apply {
                description = "下拉通知栏一键开启/关闭「宿舍静谧」模式"
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
            }
        )

        val toggleIntent = Intent(context, DormStealthReceiver::class.java).apply {
            action = ACTION_TOGGLE_STEALTH
        }
        val togglePi = PendingIntent.getBroadcast(
            context,
            NOTIF_ID,
            toggleIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val openPi = PendingIntent.getActivity(
            context,
            NOTIF_ID + 1,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val title = if (cfg.stealthActive) "Eternal · 宿舍静谧模式已开启 ☾" else "Eternal · 爱莉陪伴运行中 ♪"
        val body = if (cfg.stealthActive) {
            "已静音、藏起桌宠并开启静谧免打扰，点右侧按钮随时恢复"
        } else {
            "宿舍休息或进教室时，点右侧立刻一键静音并收起桌宠"
        }
        val actionLabel = if (cfg.stealthActive) "✿ 恢复陪伴" else "☾ 宿舍一键静谧"

        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_elysia)
            .setContentTitle(title)
            .setContentText(body)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openPi)
            .addAction(0, actionLabel, togglePi)
            .build()

        nm.notify(NOTIF_ID, notif)
    }

    fun toggleStealth(context: Context): Boolean {
        val app = context.applicationContext as? CompanionApp ?: return false
        val lifePrefs = app.container.lifeGuardPrefs
        val petStore = app.container.petStore
        val alertPolicy = app.container.alertPolicy
        val cur = lifePrefs.config.value

        return if (!cur.stealthActive) {
            // 进入宿舍静谧：记住当前状态 -> 停掉所有语音/响铃 -> 藏起桌宠 -> 开全局静谧免打扰
            val petWasOn = petStore.config.value.enabled
            val meetWasOn = alertPolicy.policy.value.meetingSilentMode

            runCatching { app.container.tts.stop() }
            runCatching { app.container.voiceClient.stop() }
            runCatching { app.container.miniMaxVoiceClient.stop() }
            runCatching { ReminderRinger.stop() }

            if (petWasOn) {
                petStore.updateConfig { it.copy(enabled = false) }
                ElysiaPetOverlayService.syncRunningState(context, false)
            }
            alertPolicy.update { it.copy(meetingSilentMode = true) }
            lifePrefs.update {
                it.copy(
                    stealthActive = true,
                    petWasEnabledBeforeStealth = petWasOn,
                    meetingWasOnBeforeStealth = meetWasOn,
                )
            }
            syncNotification(context)
            true
        } else {
            // 恢复陪伴：原样恢复静谧前的桌宠与免打扰状态
            if (cur.petWasEnabledBeforeStealth) {
                petStore.updateConfig { it.copy(enabled = true) }
                ElysiaPetOverlayService.syncRunningState(context, true)
            }
            alertPolicy.update { it.copy(meetingSilentMode = cur.meetingWasOnBeforeStealth) }
            lifePrefs.update { it.copy(stealthActive = false) }
            syncNotification(context)
            false
        }
    }
}
