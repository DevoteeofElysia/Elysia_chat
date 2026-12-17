package io.github.devoteeofelysia.companion.campus

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 统一提醒方式：彻底避免开会/上课/图书馆突然响铃的尴尬。 */
object AlertMode {
    const val OFF = 0
    const val SILENT = 1
    const val VIBRATE = 2
    const val RING = 3

    fun label(mode: Int): String = when (mode) {
        OFF -> "关闭"
        SILENT -> "静默通知"
        VIBRATE -> "震动横幅"
        RING -> "响铃闹钟"
        else -> "震动横幅"
    }

    fun shortBadge(mode: Int): String = when (mode) {
        OFF -> "🔇 关"
        SILENT -> "🔕 静默"
        VIBRATE -> "📳 震动"
        RING -> "🔔 响铃"
        else -> "📳 震动"
    }
}

data class AlertPolicy(
    /** 全局「会议/上课免打扰」：开启后，一切提醒强制降级为静默无声通知，绝不响铃也不震动。 */
    val meetingSilentMode: Boolean = false,
    /** 流光日程默认提醒方式 */
    val ddlDefaultMode: Int = AlertMode.VIBRATE,
    /** 流光日程是否开启提前 24h 预告 */
    val ddlRemind24h: Boolean = true,
    /** 流光日程是否开启提前 3h 预告 */
    val ddlRemind3h: Boolean = true,
    /** 时光课表课前提醒方式 */
    val classAlertMode: Int = AlertMode.VIBRATE,
    /** 早晚安陪伴问候提醒方式 */
    val greetingAlertMode: Int = AlertMode.VIBRATE,
) {
    /** 结合全局「会议/上课免打扰」计算实际生效的提醒方式。 */
    fun effectiveMode(requestedMode: Int): Int {
        if (requestedMode == AlertMode.OFF) return AlertMode.OFF
        return if (meetingSilentMode) AlertMode.SILENT else requestedMode
    }
}

class AlertPolicyStore(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val _policy = MutableStateFlow(load())
    val policy: StateFlow<AlertPolicy> = _policy.asStateFlow()

    private fun load(): AlertPolicy = AlertPolicy(
        meetingSilentMode = sp.getBoolean(K_MEETING_SILENT, false),
        ddlDefaultMode = sp.getInt(K_DDL_DEFAULT, AlertMode.VIBRATE).coerceIn(0, 3),
        ddlRemind24h = sp.getBoolean(K_DDL_24H, true),
        ddlRemind3h = sp.getBoolean(K_DDL_3H, true),
        classAlertMode = sp.getInt(K_CLASS_MODE, AlertMode.VIBRATE).coerceIn(0, 3),
        greetingAlertMode = sp.getInt(K_GREETING_MODE, AlertMode.VIBRATE).coerceIn(0, 2),
    )

    fun update(transform: (AlertPolicy) -> AlertPolicy): AlertPolicy {
        val next = transform(_policy.value)
        _policy.value = next
        sp.edit()
            .putBoolean(K_MEETING_SILENT, next.meetingSilentMode)
            .putInt(K_DDL_DEFAULT, next.ddlDefaultMode.coerceIn(0, 3))
            .putBoolean(K_DDL_24H, next.ddlRemind24h)
            .putBoolean(K_DDL_3H, next.ddlRemind3h)
            .putInt(K_CLASS_MODE, next.classAlertMode.coerceIn(0, 3))
            .putInt(K_GREETING_MODE, next.greetingAlertMode.coerceIn(0, 2))
            .apply()
        return next
    }

    companion object {
        private const val PREFS = "elysia_alert_policy"
        private const val K_MEETING_SILENT = "meeting_silent"
        private const val K_DDL_DEFAULT = "ddl_default_mode"
        private const val K_DDL_24H = "ddl_remind_24h"
        private const val K_DDL_3H = "ddl_remind_3h"
        private const val K_CLASS_MODE = "class_alert_mode"
        private const val K_GREETING_MODE = "greeting_alert_mode"
    }
}
