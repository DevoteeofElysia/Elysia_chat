package io.github.devoteeofelysia.companion.data.reminder

import io.github.devoteeofelysia.companion.data.db.ReminderEntity
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

object ReminderTime {

    private val HHmm = DateTimeFormatter.ofPattern("HH:mm")

    fun parseTimes(raw: String): List<LocalTime> =
        raw.split(',')
            .mapNotNull { it.trim().takeIf { t -> t.isNotEmpty() } }
            .mapNotNull { runCatching { LocalTime.parse(it, HHmm) }.getOrNull() }
            .sorted()

    fun parseWeekdays(raw: String): Set<Int> =
        raw.split(',').mapNotNull { it.trim().toIntOrNull() }.filter { it in 1..7 }.toSet()

    fun formatTimes(times: List<LocalTime>): String =
        times.sorted().joinToString(",") { it.format(HHmm) }

    /** 下次触发时间；没有则 null。 */
    fun nextTrigger(reminder: ReminderEntity, now: LocalDateTime): LocalDateTime? {
        val times = parseTimes(reminder.times)
        if (times.isEmpty()) return null

        return when (reminder.repeatType) {
            "once" -> {
                var date = reminder.onceDate
                    ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                    ?: now.toLocalDate()
                var candidate: LocalDateTime? = null
                for (offset in 0..2) {
                    val day = date.plusDays(offset.toLong())
                    val slot = times.firstOrNull { day.atTime(it).isAfter(now) }
                    if (slot != null) {
                        candidate = day.atTime(slot)
                        break
                    }
                }
                candidate
            }

            "weekly" -> {
                val weekdays = parseWeekdays(reminder.weekdays)
                if (weekdays.isEmpty()) return null
                for (offset in 0..7L) {
                    val day = now.toLocalDate().plusDays(offset)
                    if (day.dayOfWeek.value !in weekdays) continue
                    val slot = times.firstOrNull { day.atTime(it).isAfter(now) }
                    if (slot != null) return day.atTime(slot)
                }
                null
            }

            else -> {
                for (slot in times) {
                    val candidate = now.toLocalDate().atTime(slot)
                    if (candidate.isAfter(now)) return candidate
                }
                now.toLocalDate().plusDays(1).atTime(times.first())
            }
        }
    }

    fun describe(reminder: ReminderEntity): String {
        val times = parseTimes(reminder.times)
        val timeText = times.joinToString(" / ") { it.format(HHmm) }
        return when (reminder.repeatType) {
            "once" -> "一次性 $timeText"
            "weekly" -> {
                val days = parseWeekdays(reminder.weekdays)
                    .sorted()
                    .joinToString("") { weekdayLabel(it) }
                "每周$days $timeText"
            }

            else -> "每天 $timeText"
        }
    }

    fun weekdayLabel(value: Int): String = when (value) {
        1 -> "一"
        2 -> "二"
        3 -> "三"
        4 -> "四"
        5 -> "五"
        6 -> "六"
        else -> "日"
    }

    fun dayOfWeekValue(day: DayOfWeek): Int = day.value
}
