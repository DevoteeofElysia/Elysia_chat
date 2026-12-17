package io.github.devoteeofelysia.companion.campus

import android.content.Context
import io.github.devoteeofelysia.companion.exact.ExactAlarmScheduler
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class LifeGuardConfig(
    /** ☀ 早八叫醒总开关 */
    val earlyWakeEnabled: Boolean = false,
    val earlyWakeHour: Int = 7,
    val earlyWakeMinute: Int = 20,
    /** true = 仅在当天 09:00 前有早课时响铃；false = 每天按时响铃 */
    val earlyWakeOnlyOnMorningClass: Boolean = true,
    /** 🌙 深夜防报复性熬夜守护总开关 */
    val nightGuardEnabled: Boolean = false,
    val nightGuardHour: Int = 23,
    val nightGuardMinute: Int = 30,
    /** 深夜催睡后是否自动开启 90 分钟娱乐软件温和拦截 */
    val nightGuardAutoBlock: Boolean = true,
    /** 月度生活费预算（元） */
    val monthlyBudgetYuan: Double = 1500.0,
    /** 下拉通知栏「宿舍一键静谧」快捷栏是否常驻 */
    val stealthBarEnabled: Boolean = true,
    /** 当前是否处于「宿舍一键静谧」状态 */
    val stealthActive: Boolean = false,
    /** 进入隐身前是否开着桌宠（恢复时还原） */
    val petWasEnabledBeforeStealth: Boolean = false,
    /** 进入隐身前会议静默模式状态 */
    val meetingWasOnBeforeStealth: Boolean = false,
) {
    fun remainingDailyAllowance(spentThisMonth: Double, today: LocalDate = LocalDate.now()): Double {
        val ym = YearMonth.from(today)
        val remainingDays = (ym.lengthOfMonth() - today.dayOfMonth + 1).coerceAtLeast(1)
        return ((monthlyBudgetYuan - spentThisMonth) / remainingDays).coerceAtLeast(0.0)
    }
}

class LifeGuardPrefs(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val _config = MutableStateFlow(load())
    val config: StateFlow<LifeGuardConfig> = _config.asStateFlow()

    private fun load(): LifeGuardConfig = LifeGuardConfig(
        earlyWakeEnabled = sp.getBoolean(K_WAKE_ON, false),
        earlyWakeHour = sp.getInt(K_WAKE_H, 7).coerceIn(4, 11),
        earlyWakeMinute = sp.getInt(K_WAKE_M, 20).coerceIn(0, 59),
        earlyWakeOnlyOnMorningClass = sp.getBoolean(K_WAKE_CLASS_ONLY, true),
        nightGuardEnabled = sp.getBoolean(K_NIGHT_ON, false),
        nightGuardHour = sp.getInt(K_NIGHT_H, 23).coerceIn(20, 23),
        nightGuardMinute = sp.getInt(K_NIGHT_M, 30).coerceIn(0, 59),
        nightGuardAutoBlock = sp.getBoolean(K_NIGHT_BLOCK, true),
        monthlyBudgetYuan = sp.getFloat(K_BUDGET, 1500f).toDouble().coerceIn(100.0, 50000.0),
        stealthBarEnabled = sp.getBoolean(K_STEALTH_BAR, true),
        stealthActive = sp.getBoolean(K_STEALTH_ACTIVE, false),
        petWasEnabledBeforeStealth = sp.getBoolean(K_PET_BEFORE, false),
        meetingWasOnBeforeStealth = sp.getBoolean(K_MEET_BEFORE, false),
    )

    fun update(transform: (LifeGuardConfig) -> LifeGuardConfig): LifeGuardConfig {
        val next = transform(_config.value)
        _config.value = next
        sp.edit()
            .putBoolean(K_WAKE_ON, next.earlyWakeEnabled)
            .putInt(K_WAKE_H, next.earlyWakeHour)
            .putInt(K_WAKE_M, next.earlyWakeMinute)
            .putBoolean(K_WAKE_CLASS_ONLY, next.earlyWakeOnlyOnMorningClass)
            .putBoolean(K_NIGHT_ON, next.nightGuardEnabled)
            .putInt(K_NIGHT_H, next.nightGuardHour)
            .putInt(K_NIGHT_M, next.nightGuardMinute)
            .putBoolean(K_NIGHT_BLOCK, next.nightGuardAutoBlock)
            .putFloat(K_BUDGET, next.monthlyBudgetYuan.toFloat())
            .putBoolean(K_STEALTH_BAR, next.stealthBarEnabled)
            .putBoolean(K_STEALTH_ACTIVE, next.stealthActive)
            .putBoolean(K_PET_BEFORE, next.petWasEnabledBeforeStealth)
            .putBoolean(K_MEET_BEFORE, next.meetingWasOnBeforeStealth)
            .apply()
        return next
    }

    companion object {
        private const val PREFS = "elysia_life_guard"
        private const val K_WAKE_ON = "wake_on"
        private const val K_WAKE_H = "wake_h"
        private const val K_WAKE_M = "wake_m"
        private const val K_WAKE_CLASS_ONLY = "wake_class_only"
        private const val K_NIGHT_ON = "night_on"
        private const val K_NIGHT_H = "night_h"
        private const val K_NIGHT_M = "night_m"
        private const val K_NIGHT_BLOCK = "night_block"
        private const val K_BUDGET = "monthly_budget"
        private const val K_STEALTH_BAR = "stealth_bar"
        private const val K_STEALTH_ACTIVE = "stealth_active"
        private const val K_PET_BEFORE = "pet_before"
        private const val K_MEET_BEFORE = "meet_before"

        fun scheduleAlarms(context: Context, cfg: LifeGuardConfig) {
            // 1. 早八叫醒（走系统最高优先级 setAlarmClock）
            val wakeIntent = ExactAlarmScheduler.buildReceiverIntent(
                context,
                ExactAlarmScheduler.KIND_EARLY_WAKE,
            )
            if (cfg.earlyWakeEnabled) {
                val at = nextTimeMillis(cfg.earlyWakeHour, cfg.earlyWakeMinute)
                ExactAlarmScheduler.scheduleAlarmClock(
                    context,
                    ExactAlarmScheduler.REQ_EARLY_WAKE,
                    at,
                    wakeIntent,
                )
            } else {
                ExactAlarmScheduler.cancel(context, ExactAlarmScheduler.REQ_EARLY_WAKE, wakeIntent)
            }

            // 2. 深夜防熬夜守护
            val nightIntent = ExactAlarmScheduler.buildReceiverIntent(
                context,
                ExactAlarmScheduler.KIND_NIGHT_GUARD,
            )
            if (cfg.nightGuardEnabled) {
                val at = nextTimeMillis(cfg.nightGuardHour, cfg.nightGuardMinute)
                ExactAlarmScheduler.scheduleExactIdle(
                    context,
                    ExactAlarmScheduler.REQ_NIGHT_GUARD,
                    at,
                    nightIntent,
                )
            } else {
                ExactAlarmScheduler.cancel(context, ExactAlarmScheduler.REQ_NIGHT_GUARD, nightIntent)
            }
        }

        private fun nextTimeMillis(hour: Int, minute: Int): Long {
            val now = LocalDateTime.now()
            var target = now.toLocalDate().atTime(hour.coerceIn(0, 23), minute.coerceIn(0, 59))
            if (!target.isAfter(now)) target = target.plusDays(1)
            return target.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        }
    }
}
