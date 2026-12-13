package io.github.devoteeofelysia.companion.study

import android.content.Context
import java.time.LocalDate
import java.util.Calendar
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class StudyPhase { IDLE, FOCUSING, BREAK }

data class StudyConfig(
    val focusMinutes: Int = 25,
    val breakMinutes: Int = 5,
    val scheduleEnabled: Boolean = false,
    val scheduleStartHour: Int = 19,
    val scheduleStartMinute: Int = 0,
    val scheduleEndHour: Int = 22,
    val scheduleEndMinute: Int = 0,
    val blockedPackages: Set<String> = emptySet(),
    val whitelistPackages: Set<String> = emptySet(),
    val sameAppLimitMinutes: Int = 15,
    val overstayAutoBlock: Boolean = true,
    val gentleLockEnabled: Boolean = true,
    val linkPetAndMemory: Boolean = true,
) {
    fun isWithinSchedule(now: Calendar = Calendar.getInstance()): Boolean {
        if (!scheduleEnabled) return false
        val cur = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        val start = scheduleStartHour * 60 + scheduleStartMinute
        val end = scheduleEndHour * 60 + scheduleEndMinute
        return if (start <= end) {
            cur in start until end
        } else {
            cur >= start || cur < end
        }
    }
}

data class StudyState(
    val phase: StudyPhase = StudyPhase.IDLE,
    val phaseEndAt: Long = 0L,
    val plannedFocusMinutes: Int = 25,
    val activeBySchedule: Boolean = false,
    val todayDate: String = "",
    val todayFocusMinutes: Int = 0,
    val streakDays: Int = 0,
    val lastCheckInDate: String = "",
    val todayInterceptCount: Int = 0,
) {
    val isSupervising: Boolean
        get() = phase == StudyPhase.FOCUSING || activeBySchedule

    fun remainingSeconds(now: Long = System.currentTimeMillis()): Int =
        if (phaseEndAt <= now) 0 else ((phaseEndAt - now) / 1000L).toInt()
}

/**
 * 乐土自习室配置、实时状态与打卡统计持久化存储。
 */
class StudyStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _config = MutableStateFlow(readConfig())
    val config: StateFlow<StudyConfig> = _config.asStateFlow()

    private val _state = MutableStateFlow(refreshDate(readState()))
    val state: StateFlow<StudyState> = _state.asStateFlow()

    fun updateConfig(transform: (StudyConfig) -> StudyConfig): StudyConfig {
        val next = transform(_config.value)
        _config.value = next
        prefs.edit()
            .putInt("focus_minutes", next.focusMinutes.coerceIn(5, 180))
            .putInt("break_minutes", next.breakMinutes.coerceIn(1, 30))
            .putBoolean("schedule_enabled", next.scheduleEnabled)
            .putInt("schedule_start_h", next.scheduleStartHour.coerceIn(0, 23))
            .putInt("schedule_start_m", next.scheduleStartMinute.coerceIn(0, 59))
            .putInt("schedule_end_h", next.scheduleEndHour.coerceIn(0, 23))
            .putInt("schedule_end_m", next.scheduleEndMinute.coerceIn(0, 59))
            .putStringSet("blocked_pkgs", next.blockedPackages)
            .putStringSet("whitelist_pkgs", next.whitelistPackages)
            .putInt("same_app_limit_min", next.sameAppLimitMinutes.coerceIn(2, 90))
            .putBoolean("overstay_auto_block", next.overstayAutoBlock)
            .putBoolean("gentle_lock", next.gentleLockEnabled)
            .putBoolean("link_pet_memory", next.linkPetAndMemory)
            .apply()
        return next
    }

    fun startFocus(minutes: Int = _config.value.focusMinutes, now: Long = System.currentTimeMillis()): StudyState {
        val cur = refreshDate(_state.value)
        val next = cur.copy(
            phase = StudyPhase.FOCUSING,
            phaseEndAt = now + minutes * 60_000L,
            plannedFocusMinutes = minutes,
        )
        saveState(next)
        return next
    }

    fun startBreak(minutes: Int = _config.value.breakMinutes, now: Long = System.currentTimeMillis()): StudyState {
        val cur = refreshDate(_state.value)
        val next = cur.copy(
            phase = StudyPhase.BREAK,
            phaseEndAt = now + minutes * 60_000L,
        )
        saveState(next)
        return next
    }

    fun stopSession(): StudyState {
        val cur = refreshDate(_state.value)
        val next = cur.copy(phase = StudyPhase.IDLE, phaseEndAt = 0L, activeBySchedule = false)
        saveState(next)
        return next
    }

    fun setScheduleActive(active: Boolean) {
        val cur = refreshDate(_state.value)
        if (cur.activeBySchedule != active) {
            saveState(cur.copy(activeBySchedule = active))
        }
    }

    fun recordFocusCompleted(completedMinutes: Int): StudyState {
        val cur = refreshDate(_state.value)
        val today = LocalDate.now().toString()
        val yesterday = LocalDate.now().minusDays(1).toString()
        val nextStreak = when (cur.lastCheckInDate) {
            today -> cur.streakDays.coerceAtLeast(1)
            yesterday -> cur.streakDays + 1
            else -> 1
        }
        val next = cur.copy(
            todayDate = today,
            todayFocusMinutes = cur.todayFocusMinutes + completedMinutes.coerceAtLeast(1),
            streakDays = nextStreak,
            lastCheckInDate = today,
        )
        saveState(next)
        return next
    }

    fun recordIntercept(): StudyState {
        val cur = refreshDate(_state.value)
        val next = cur.copy(todayInterceptCount = cur.todayInterceptCount + 1)
        saveState(next)
        return next
    }

    private fun refreshDate(cur: StudyState): StudyState {
        val today = LocalDate.now().toString()
        return if (cur.todayDate == today) cur
        else cur.copy(todayDate = today, todayFocusMinutes = 0, todayInterceptCount = 0)
    }

    private fun saveState(next: StudyState) {
        _state.value = next
        prefs.edit()
            .putString("phase", next.phase.name)
            .putLong("phase_end_at", next.phaseEndAt)
            .putInt("planned_focus_min", next.plannedFocusMinutes)
            .putBoolean("active_by_schedule", next.activeBySchedule)
            .putString("today_date", next.todayDate)
            .putInt("today_focus_min", next.todayFocusMinutes)
            .putInt("streak_days", next.streakDays)
            .putString("last_checkin_date", next.lastCheckInDate)
            .putInt("today_intercept", next.todayInterceptCount)
            .apply()
    }

    private fun readConfig(): StudyConfig = StudyConfig(
        focusMinutes = prefs.getInt("focus_minutes", 25).coerceIn(5, 180),
        breakMinutes = prefs.getInt("break_minutes", 5).coerceIn(1, 30),
        scheduleEnabled = prefs.getBoolean("schedule_enabled", false),
        scheduleStartHour = prefs.getInt("schedule_start_h", 19).coerceIn(0, 23),
        scheduleStartMinute = prefs.getInt("schedule_start_m", 0).coerceIn(0, 59),
        scheduleEndHour = prefs.getInt("schedule_end_h", 22).coerceIn(0, 23),
        scheduleEndMinute = prefs.getInt("schedule_end_m", 0).coerceIn(0, 59),
        blockedPackages = prefs.getStringSet("blocked_pkgs", emptySet())?.toSet() ?: emptySet(),
        whitelistPackages = prefs.getStringSet("whitelist_pkgs", emptySet())?.toSet() ?: emptySet(),
        sameAppLimitMinutes = prefs.getInt("same_app_limit_min", 15).coerceIn(2, 90),
        overstayAutoBlock = prefs.getBoolean("overstay_auto_block", true),
        gentleLockEnabled = prefs.getBoolean("gentle_lock", true),
        linkPetAndMemory = prefs.getBoolean("link_pet_memory", true),
    )

    private fun readState(): StudyState {
        val phase = runCatching {
            StudyPhase.valueOf(prefs.getString("phase", StudyPhase.IDLE.name) ?: StudyPhase.IDLE.name)
        }.getOrDefault(StudyPhase.IDLE)
        return StudyState(
            phase = phase,
            phaseEndAt = prefs.getLong("phase_end_at", 0L),
            plannedFocusMinutes = prefs.getInt("planned_focus_min", 25),
            activeBySchedule = prefs.getBoolean("active_by_schedule", false),
            todayDate = prefs.getString("today_date", "") ?: "",
            todayFocusMinutes = prefs.getInt("today_focus_min", 0),
            streakDays = prefs.getInt("streak_days", 0),
            lastCheckInDate = prefs.getString("last_checkin_date", "") ?: "",
            todayInterceptCount = prefs.getInt("today_intercept", 0),
        )
    }

    companion object {
        private const val PREFS_NAME = "elysia_study_prefs"

        val URGE_QUOTES = listOf(
            "哎呀，偷偷点开别的地方被爱莉抓个正着咯♪ 先把这轮专注坚持完，爱莉再陪你玩好不好？",
            "唔…答应过要一起认真学习的哦，怎么才一会儿就想溜号啦♪ 快回去吧！",
            "粉色妖精小姐正在盯着你呢♪ 现在忍住这一秒，待会儿休息时我吹小喇叭夸你！",
            "好啦好啦，把分心的小念头收进泡泡里戳破吧～专心学完这一段，你一定超有成就感的♪",
            "被爱莉拦下来是不是有点不好意思呀？没关系，现在回到书桌前还来得及哦♪",
            "今天努力的每一分钟，都会变成以后闪闪发光的星光呢♪ 乖乖回去继续学习吧！",
        )

        val OVERSTAY_SMS_QUOTES = listOf(
            "唔…你已经在「%s」连续待了 %d 分钟啦，可别忘了我们约好正在学习哦♪ 快回来吧～",
            "叮咚～爱莉的督学短信到了！你在「%s」停留满 %d 分钟啦，查完资料就赶紧切回学习吧♪",
            "小心刷忘我咯♪ 你已经在「%s」待了 %d 分钟啦，爱莉在自习室等你回来呢！",
        )
    }
}
