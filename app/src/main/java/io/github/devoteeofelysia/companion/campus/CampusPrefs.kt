package io.github.devoteeofelysia.companion.campus

import android.content.Context
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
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
}

data class CampusConfig(
    val autoSyncCalendar: Boolean = true,
    val classAutoStudyLock: Boolean = false,
    val preClassReminderMinutes: Int = 10,
    val semesterStartEpochDay: Long = defaultSemesterStartEpochDay(),
) {
    fun currentWeek(today: LocalDate = LocalDate.now()): Int {
        val diff = ChronoUnit.DAYS.between(LocalDate.ofEpochDay(semesterStartEpochDay), today)
        return ((diff / 7L).toInt() + 1).coerceIn(1, 25)
    }

    fun isOddWeek(today: LocalDate = LocalDate.now()): Boolean = currentWeek(today) % 2 == 1

    companion object {
        fun defaultSemesterStartEpochDay(): Long {
            val today = LocalDate.now()
            val monday = today.with(DayOfWeek.MONDAY)
            return monday.minusWeeks(13).toEpochDay()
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
    )

    fun update(transform: (CampusConfig) -> CampusConfig) {
        val next = transform(_config.value)
        _config.value = next
        sp.edit()
            .putBoolean(KEY_AUTO_SYNC_CAL, next.autoSyncCalendar)
            .putBoolean(KEY_CLASS_AUTO_LOCK, next.classAutoStudyLock)
            .putInt(KEY_PRE_CLASS_MIN, next.preClassReminderMinutes)
            .putLong(KEY_SEMESTER_START, next.semesterStartEpochDay)
            .apply()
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

        /** 大学通用 10 节作息表（可按节次快速选择）。 */
        val DEFAULT_PERIODS: List<PeriodTime> = listOf(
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

        fun periodRangeTimes(startPeriod: Int, endPeriod: Int): Pair<PeriodTime, PeriodTime> {
            val s = DEFAULT_PERIODS[(startPeriod - 1).coerceIn(0, DEFAULT_PERIODS.lastIndex)]
            val e = DEFAULT_PERIODS[(endPeriod - 1).coerceIn(0, DEFAULT_PERIODS.lastIndex)]
            return s to e
        }
    }
}
