package io.github.devoteeofelysia.companion

import io.github.devoteeofelysia.companion.data.db.ReminderEntity
import io.github.devoteeofelysia.companion.data.reminder.ReminderTime
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReminderTimeTest {

    @Test
    fun dailyPicksNextSlot() {
        val reminder = ReminderEntity(title = "t", repeatType = "daily", times = "08:00,21:30", createdAt = 0)
        val now = LocalDateTime.of(2026, 11, 6, 9, 0)
        assertEquals(LocalDateTime.of(2026, 11, 6, 21, 30), ReminderTime.nextTrigger(reminder, now))
    }

    @Test
    fun dailyRollsToTomorrow() {
        val reminder = ReminderEntity(title = "t", repeatType = "daily", times = "08:00", createdAt = 0)
        val now = LocalDateTime.of(2026, 11, 6, 9, 0)
        assertEquals(LocalDateTime.of(2026, 11, 7, 8, 0), ReminderTime.nextTrigger(reminder, now))
    }

    @Test
    fun weeklySkipsToMatchingDay() {
        // 2026-11-06 是周五，下一次周一是 11-09
        val reminder = ReminderEntity(title = "t", repeatType = "weekly", weekdays = "1", times = "07:00", createdAt = 0)
        val now = LocalDateTime.of(2026, 11, 6, 9, 0)
        assertEquals(LocalDateTime.of(2026, 11, 9, 7, 0), ReminderTime.nextTrigger(reminder, now))
    }

    @Test
    fun weeklyWithoutWeekdaysHasNoTrigger() {
        val reminder = ReminderEntity(title = "t", repeatType = "weekly", weekdays = "", times = "07:00", createdAt = 0)
        assertNull(ReminderTime.nextTrigger(reminder, LocalDateTime.of(2026, 11, 6, 9, 0)))
    }

    @Test
    fun parseTimesIgnoresInvalidInput() {
        assertEquals(2, ReminderTime.parseTimes("21:30, 08:00").size)
        assertEquals(0, ReminderTime.parseTimes("oops").size)
    }
}
