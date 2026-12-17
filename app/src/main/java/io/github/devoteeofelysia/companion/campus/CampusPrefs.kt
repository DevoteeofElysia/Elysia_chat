package io.github.devoteeofelysia.companion.campus

import android.content.Context
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class PeriodTime(
    val period: Int,
    val startHour: Int,
    val startMinute: Int,
    val endHour: Int,
    val endMinute: Int,
) {
    fun startLabel(): String = "%02d:%02d".format(startHour, startMinute)
    fun endLabel(): String = "%02d:%02d".format(endHour, endMinute)
    fun startMinutes(): Int = startHour * 60 + startMinute
    fun endMinutes(): Int = endHour * 60 + endMinute
}

data class CampusConfig(
    val autoSyncCalendar: Boolean = true,
    val classAutoStudyLock: Boolean = false,
    val preClassReminderMinutes: Int = 10,
    val semesterStartEpochDay: Long = defaultSemesterStartEpochDay(),
    val periods: List<PeriodTime> = CampusPrefs.PRESET_0830,
) {
    fun currentWeek(today: LocalDate = LocalDate.now()): Int {
        val diff = ChronoUnit.DAYS.between(LocalDate.ofEpochDay(semesterStartEpochDay), today)
        return ((diff / 7L).toInt() + 1).coerceIn(1, 25)
    }

    fun isOddWeek(today: LocalDate = LocalDate.now()): Boolean = currentWeek(today) % 2 == 1

    fun periodRangeTimes(startPeriod: Int, endPeriod: Int): Pair<PeriodTime, PeriodTime> {
        val list = periods.ifEmpty { CampusPrefs.PRESET_0830 }
        val s = list[(startPeriod - 1).coerceIn(0, list.lastIndex)]
        val e = list[(endPeriod - 1).coerceIn(0, list.lastIndex)]
        return s to e
    }

    companion object {
        fun defaultSemesterStartEpochDay(): Long {
            val today = LocalDate.now()
            val monday = today.with(DayOfWeek.MONDAY)
            return monday.minusWeeks(14).toEpochDay()
        }
    }
}

class CampusPrefs(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _config = MutableStateFlow(load())
    val config: StateFlow<CampusConfig> = _config.asStateFlow()

    private fun load(): CampusConfig = CampusConfig(
        autoSyncCalendar = sp.getBoolean(KEY_AUTO_SYNC_CAL, true),
        classAutoStudyLock = sp.getBoolean(KEY_CLASS_AUTO_LOCK, false),
        preClassReminderMinutes = sp.getInt(KEY_PRE_CLASS_MIN, 10).coerceIn(5, 30),
        semesterStartEpochDay = sp.getLong(KEY_SEMESTER_START, CampusConfig.defaultSemesterStartEpochDay()),
        periods = parsePeriods(sp.getString(KEY_PERIODS, null)) ?: PRESET_0830,
    )

    fun update(transform: (CampusConfig) -> CampusConfig) {
        val next = transform(_config.value)
        _config.value = next
        sp.edit()
            .putBoolean(KEY_AUTO_SYNC_CAL, next.autoSyncCalendar)
            .putBoolean(KEY_CLASS_AUTO_LOCK, next.classAutoStudyLock)
            .putInt(KEY_PRE_CLASS_MIN, next.preClassReminderMinutes)
            .putLong(KEY_SEMESTER_START, next.semesterStartEpochDay)
            .putString(KEY_PERIODS, serializePeriods(next.periods))
            .apply()
    }

    fun setPeriods(periods: List<PeriodTime>) {
        if (periods.size != 10) return
        update { it.copy(periods = periods) }
    }

    /**
     * 当用户在课表里自定义了某门课的起止时钟时，自动同步更新左侧对应节次的时间栏，
     * 保证左侧标尺与用户自定义的时间严格一致。
     */
    fun syncPeriodsFromCourse(
        startPeriod: Int,
        endPeriod: Int,
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int,
    ) {
        val sp = startPeriod.coerceIn(1, 10)
        val ep = endPeriod.coerceIn(sp, 10)
        val startMin = startHour * 60 + startMinute
        val endMin = endHour * 60 + endMinute
        if (endMin <= startMin) return

        val next = _config.value.periods.toMutableList()
        if (next.size != 10) return

        val count = ep - sp + 1
        if (count == 1) {
            next[sp - 1] = PeriodTime(sp, startHour, startMinute, endHour, endMinute)
        } else {
            // 多节连堂：按每节间留 10 分钟课间（若总时长较短则自动缩减课间）均匀拆分到每一节
            val totalSpan = endMin - startMin
            val breakMin = if (totalSpan >= count * 35 + (count - 1) * 10) 10 else 5
            val classSpan = ((totalSpan - breakMin * (count - 1)) / count).coerceAtLeast(15)
            for (i in 0 until count) {
                val pIdx = sp - 1 + i
                val pStart = if (i == 0) startMin else startMin + i * (classSpan + breakMin)
                val pEnd = if (i == count - 1) endMin else (pStart + classSpan).coerceAtMost(endMin)
                next[pIdx] = PeriodTime(
                    period = pIdx + 1,
                    startHour = (pStart / 60).coerceIn(0, 23),
                    startMinute = (pStart % 60).coerceIn(0, 59),
                    endHour = (pEnd / 60).coerceIn(0, 23),
                    endMinute = (pEnd % 60).coerceIn(0, 59),
                )
            }
        }
        setPeriods(next)
    }

    fun setCurrentWeek(weekNumber: Int) {
        val clamped = weekNumber.coerceIn(1, 25)
        val monday = LocalDate.now().with(DayOfWeek.MONDAY)
        val start = monday.minusWeeks((clamped - 1).toLong()).toEpochDay()
        update { it.copy(semesterStartEpochDay = start) }
    }

    companion object {
        private const val PREFS_NAME = "elysia_campus_prefs"
        private const val KEY_AUTO_SYNC_CAL = "auto_sync_cal"
        private const val KEY_CLASS_AUTO_LOCK = "class_auto_lock"
        private const val KEY_PRE_CLASS_MIN = "pre_class_min"
        private const val KEY_SEMESTER_START = "semester_start_day"
        private const val KEY_PERIODS = "custom_periods_v1"

        /** 预设 A：08:30 上第一节、12:10 午休下课（含西工大等高校通用作息）。 */
        val PRESET_0830: List<PeriodTime> = listOf(
            PeriodTime(1, 8, 30, 9, 15),
            PeriodTime(2, 9, 25, 10, 10),
            PeriodTime(3, 10, 30, 11, 15),
            PeriodTime(4, 11, 25, 12, 10),
            PeriodTime(5, 14, 0, 14, 45),
            PeriodTime(6, 14, 55, 15, 40),
            PeriodTime(7, 16, 0, 16, 45),
            PeriodTime(8, 16, 55, 17, 40),
            PeriodTime(9, 19, 0, 19, 45),
            PeriodTime(10, 19, 55, 20, 40),
        )

        /** 预设 B：08:00 早八、11:50 午休下课。 */
        val PRESET_0800: List<PeriodTime> = listOf(
            PeriodTime(1, 8, 0, 8, 45),
            PeriodTime(2, 8, 55, 9, 40),
            PeriodTime(3, 10, 10, 10, 55),
            PeriodTime(4, 11, 5, 11, 50),
            PeriodTime(5, 14, 0, 14, 45),
            PeriodTime(6, 14, 55, 15, 40),
            PeriodTime(7, 16, 0, 16, 45),
            PeriodTime(8, 16, 55, 17, 40),
            PeriodTime(9, 19, 0, 19, 45),
            PeriodTime(10, 19, 55, 20, 40),
        )

        val DEFAULT_PERIODS: List<PeriodTime> = PRESET_0830

        fun periodRangeTimes(
            startPeriod: Int,
            endPeriod: Int,
            periods: List<PeriodTime> = PRESET_0830,
        ): Pair<PeriodTime, PeriodTime> {
            val list = periods.ifEmpty { PRESET_0830 }
            val s = list[(startPeriod - 1).coerceIn(0, list.lastIndex)]
            val e = list[(endPeriod - 1).coerceIn(0, list.lastIndex)]
            return s to e
        }

        /** 根据起止时钟自动匹配最贴合的起始与结束节次。 */
        fun matchPeriodRange(
            startHour: Int,
            startMinute: Int,
            endHour: Int,
            endMinute: Int,
            periods: List<PeriodTime>,
        ): Pair<Int, Int> {
            val list = periods.ifEmpty { PRESET_0830 }
            val sMin = startHour * 60 + startMinute
            val eMin = endHour * 60 + endMinute
            val startP = list.minByOrNull { abs(it.startMinutes() - sMin) }?.period ?: 1
            val endP = list.minByOrNull { abs(it.endMinutes() - eMin) }?.period ?: startP
            return startP.coerceIn(1, 10) to endP.coerceIn(startP.coerceIn(1, 10), 10)
        }

        fun serializePeriods(periods: List<PeriodTime>): String =
            periods.joinToString("|") { "${it.startLabel()}-${it.endLabel()}" }

        fun parsePeriods(raw: String?): List<PeriodTime>? {
            if (raw.isNullOrBlank()) return null
            val items = raw.split("|")
            if (items.size != 10) return null
            val out = ArrayList<PeriodTime>(10)
            items.forEachIndexed { idx, seg ->
                val pair = seg.split("-")
                if (pair.size != 2) return null
                val s = parseHm(pair[0]) ?: return null
                val e = parseHm(pair[1]) ?: return null
                out += PeriodTime(idx + 1, s.first, s.second, e.first, e.second)
            }
            return out
        }

        fun parseHm(text: String): Pair<Int, Int>? {
            val p = text.trim().split(":")
            if (p.size != 2) return null
            val h = p[0].toIntOrNull() ?: return null
            val m = p[1].toIntOrNull() ?: return null
            if (h !in 0..23 || m !in 0..59) return null
            return h to m
        }
    }
}
