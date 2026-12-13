package io.github.devoteeofelysia.companion.pet

import android.content.Context
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class PetConfig(
    val enabled: Boolean = false,
    val alwaysOnTop: Boolean = true,
    val bootAutoStart: Boolean = false,
    val allowOffscreenEdge: Boolean = true,
    val muted: Boolean = false,
    val gameSafeMode: Boolean = true,
    val scale: Float = 1.0f,
    val alpha: Float = 0.95f,
    val speed: Float = 1.0f,
    val physicsEnabled: Boolean = true,
    val strokeEnabled: Boolean = true,
    val multiTapEnabled: Boolean = true,
    val nightSenseEnabled: Boolean = true,
    val appEventLinkEnabled: Boolean = true,
)

data class PetState(
    val affection: Int = 0,
    val mood: Int = 75,
    val pose: String = POSE_SWING,
    val dailyAffectionDate: String = "",
    val dailyAffectionGain: Int = 0,
    val lastInteractAt: Long = System.currentTimeMillis(),
) {
    val level: Int
        get() = when {
            affection >= 700 -> 5
            affection >= 350 -> 4
            affection >= 150 -> 3
            affection >= 50 -> 2
            else -> 1
        }

    val levelTitle: String
        get() = when (level) {
            5 -> "真我永恒 ♪"
            4 -> "粉色约定"
            3 -> "心意相通"
            2 -> "乐土同行"
            else -> "初次邂逅"
        }

    val nextLevelThreshold: Int
        get() = when (level) {
            1 -> 50
            2 -> 150
            3 -> 350
            4 -> 700
            else -> 700
        }

    val moodLabel: String
        get() = when {
            mood >= 85 -> "雀跃 ♪"
            mood >= 60 -> "明朗"
            mood >= 35 -> "撒娇"
            else -> "委屈 / 犯困"
        }

    companion object {
        const val POSE_SWING = "swing"
        const val POSE_TRUMPET = "trumpet"
    }
}

data class PetDeltaResult(
    val affectionAdded: Int,
    val leveledUp: Boolean,
    val newLevel: Int,
    val newLevelTitle: String,
    val state: PetState,
)

/**
 * 桌宠配置与好感/心情持久化存储，使用独立 SharedPreferences + StateFlow，
 * 供前台悬浮窗服务与偏好设置界面实时双向同步。
 */
class PetStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _config = MutableStateFlow(readConfig())
    val config: StateFlow<PetConfig> = _config.asStateFlow()

    private val _state = MutableStateFlow(readState())
    val state: StateFlow<PetState> = _state.asStateFlow()

    fun updateConfig(transform: (PetConfig) -> PetConfig): PetConfig {
        val next = transform(_config.value)
        _config.value = next
        prefs.edit()
            .putBoolean("enabled", next.enabled)
            .putBoolean("always_on_top", next.alwaysOnTop)
            .putBoolean("boot_auto_start", next.bootAutoStart)
            .putBoolean("allow_offscreen_edge", next.allowOffscreenEdge)
            .putBoolean("muted", next.muted)
            .putBoolean("game_safe_mode", next.gameSafeMode)
            .putFloat("scale", next.scale.coerceIn(0.65f, 1.45f))
            .putFloat("alpha", next.alpha.coerceIn(0.35f, 1.0f))
            .putFloat("speed", next.speed.coerceIn(0.5f, 1.8f))
            .putBoolean("physics_enabled", next.physicsEnabled)
            .putBoolean("stroke_enabled", next.strokeEnabled)
            .putBoolean("multi_tap_enabled", next.multiTapEnabled)
            .putBoolean("night_sense_enabled", next.nightSenseEnabled)
            .putBoolean("app_event_link_enabled", next.appEventLinkEnabled)
            .apply()
        return next
    }

    fun togglePose(): String {
        val cur = _state.value
        val nextPose = if (cur.pose == PetState.POSE_SWING) PetState.POSE_TRUMPET else PetState.POSE_SWING
        saveState(cur.copy(pose = nextPose))
        return nextPose
    }

    fun setPose(pose: String) {
        val cur = _state.value
        if (cur.pose != pose) saveState(cur.copy(pose = pose))
    }

    /**
     * 应用一次互动或联动事件的好感与心情变更：
     * - 好感度只增不减，带每日上限 (+60) 防刷；
     * - 心情值在 0..100 之间实时浮动。
     */
    fun applyInteraction(
        affectionDelta: Int,
        moodDelta: Int,
        now: Long = System.currentTimeMillis(),
    ): PetDeltaResult {
        val decayed = applyNaturalDecay(_state.value, now)
        val today = LocalDate.now().toString()
        val todayGain = if (decayed.dailyAffectionDate == today) decayed.dailyAffectionGain else 0
        val allowedGain = if (affectionDelta > 0) {
            (DAILY_AFFECTION_CAP - todayGain).coerceAtLeast(0).coerceAtMost(affectionDelta)
        } else {
            0
        }
        val oldLevel = decayed.level
        val next = decayed.copy(
            affection = decayed.affection + allowedGain,
            mood = (decayed.mood + moodDelta).coerceIn(0, 100),
            dailyAffectionDate = today,
            dailyAffectionGain = todayGain + allowedGain,
            lastInteractAt = now,
        )
        saveState(next)
        return PetDeltaResult(
            affectionAdded = allowedGain,
            leveledUp = next.level > oldLevel,
            newLevel = next.level,
            newLevelTitle = next.levelTitle,
            state = next,
        )
    }

    /** 每隔 2 小时无互动时心情自然缓降 -2，最低只降到 50 平静线。 */
    fun refreshDecay(now: Long = System.currentTimeMillis()): PetState {
        val cur = _state.value
        val next = applyNaturalDecay(cur, now)
        if (next != cur) saveState(next)
        return next
    }

    private fun applyNaturalDecay(cur: PetState, now: Long): PetState {
        val elapsedHours = ((now - cur.lastInteractAt) / (2L * 3600L * 1000L)).toInt()
        if (elapsedHours <= 0 || cur.mood <= 50) return cur
        val nextMood = (cur.mood - elapsedHours * 2).coerceAtLeast(50)
        return cur.copy(mood = nextMood, lastInteractAt = now)
    }

    private fun saveState(next: PetState) {
        _state.value = next
        prefs.edit()
            .putInt("affection", next.affection)
            .putInt("mood", next.mood)
            .putString("pose", next.pose)
            .putString("daily_aff_date", next.dailyAffectionDate)
            .putInt("daily_aff_gain", next.dailyAffectionGain)
            .putLong("last_interact_at", next.lastInteractAt)
            .apply()
    }

    private fun readConfig(): PetConfig = PetConfig(
        enabled = prefs.getBoolean("enabled", false),
        alwaysOnTop = prefs.getBoolean("always_on_top", true),
        bootAutoStart = prefs.getBoolean("boot_auto_start", false),
        allowOffscreenEdge = prefs.getBoolean("allow_offscreen_edge", true),
        muted = prefs.getBoolean("muted", false),
        gameSafeMode = prefs.getBoolean("game_safe_mode", true),
        scale = prefs.getFloat("scale", 1.0f).coerceIn(0.65f, 1.45f),
        alpha = prefs.getFloat("alpha", 0.95f).coerceIn(0.35f, 1.0f),
        speed = prefs.getFloat("speed", 1.0f).coerceIn(0.5f, 1.8f),
        physicsEnabled = prefs.getBoolean("physics_enabled", true),
        strokeEnabled = prefs.getBoolean("stroke_enabled", true),
        multiTapEnabled = prefs.getBoolean("multi_tap_enabled", true),
        nightSenseEnabled = prefs.getBoolean("night_sense_enabled", true),
        appEventLinkEnabled = prefs.getBoolean("app_event_link_enabled", true),
    )

    private fun readState(): PetState = PetState(
        affection = prefs.getInt("affection", 0).coerceAtLeast(0),
        mood = prefs.getInt("mood", 75).coerceIn(0, 100),
        pose = prefs.getString("pose", PetState.POSE_SWING) ?: PetState.POSE_SWING,
        dailyAffectionDate = prefs.getString("daily_aff_date", "") ?: "",
        dailyAffectionGain = prefs.getInt("daily_aff_gain", 0),
        lastInteractAt = prefs.getLong("last_interact_at", System.currentTimeMillis()),
    )

    companion object {
        private const val PREFS_NAME = "elysia_pet_prefs"
        const val DAILY_AFFECTION_CAP = 60
    }
}
