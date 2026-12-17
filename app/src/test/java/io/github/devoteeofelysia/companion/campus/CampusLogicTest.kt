package io.github.devoteeofelysia.companion.campus

import io.github.devoteeofelysia.companion.data.db.CourseEntity
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CampusLogicTest {

    @Test
    fun ocrMessageRoundTrip() {
        val raw = PhotoOcrHelper.buildUserMessage(
            fileName = "ocr_12345.jpg",
            ocrText = "求极限 lim(x->0) (sin x - x) / x^3",
            instruction = "请帮我讲透这道题",
        )
        val parsed = PhotoOcrHelper.parseUserMessage(raw)
        assertNotNull(parsed)
        assertEquals("ocr_12345.jpg", parsed!!.fileName)
        assertEquals("请帮我讲透这道题", parsed.instruction)
        assertEquals("求极限 lim(x->0) (sin x - x) / x^3", parsed.ocrText)
        assertNull(PhotoOcrHelper.parseUserMessage("普通聊天消息"))
    }

    @Test
    fun nextCourseStartAdvancesToNextWeekIfPassed() {
        val mondayNine = LocalDateTime.of(2026, 12, 14, 9, 0) // Monday 09:00
        val course = CourseEntity(
            name = "高等数学",
            dayOfWeek = 1,
            startPeriod = 1,
            endPeriod = 2,
            startHour = 8,
            startMinute = 0,
            endHour = 9,
            endMinute = 40,
        )
        val nextMs = CampusAlarmScheduler.nextCourseStartMillis(course, now = mondayNine)
        assertNotNull(nextMs)
        val expected = LocalDateTime.of(2026, 12, 21, 8, 0)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        assertEquals(expected, nextMs)
    }

    @Test
    fun periodRangeMapsCleanly() {
        val (s, e) = CampusPrefs.periodRangeTimes(3, 4, CampusPrefs.PRESET_0830)
        assertEquals("10:30", s.startLabel())
        assertEquals("12:10", e.endLabel())
        val (sp, ep) = CampusPrefs.matchPeriodRange(8, 30, 10, 10, CampusPrefs.PRESET_0830)
        assertEquals(1, sp)
        assertEquals(2, ep)
        assertEquals(6_000_000L, CalendarSyncManager.parseRfcDurationMillis("P6000S"))
        assertEquals(listOf(1, 3, 5), CalendarSyncManager.parseByDayList("FREQ=WEEKLY;BYDAY=MO,WE,FR"))
        val cfg = CampusConfig(semesterStartEpochDay = LocalDate.of(2026, 9, 7).toEpochDay())
        assertTrue(cfg.currentWeek(LocalDate.of(2026, 9, 14)) == 2)
    }

    @Test
    fun meetingSilentModeDowngradesRingToSilent() {
        val meetingOn = AlertPolicy(meetingSilentMode = true)
        assertEquals(AlertMode.SILENT, meetingOn.effectiveMode(AlertMode.RING))
        assertEquals(AlertMode.SILENT, meetingOn.effectiveMode(AlertMode.VIBRATE))
        assertEquals(AlertMode.OFF, meetingOn.effectiveMode(AlertMode.OFF))

        val normal = AlertPolicy(meetingSilentMode = false)
        assertEquals(AlertMode.RING, normal.effectiveMode(AlertMode.RING))
    }

    @Test
    fun expenseParserDetectsSpendingAndIgnoresQuestions() {
        val meal = ExpenseParser.parse("刚在食堂吃了顿麻辣香锅花了 26 块")
        assertNotNull(meal)
        assertEquals(26.0, meal!!.amount, 0.01)
        assertEquals("餐饮", meal.category)

        val tea = ExpenseParser.parse("买了一杯瑞幸咖啡15.5元")
        assertNotNull(tea)
        assertEquals(15.5, tea!!.amount, 0.01)
        assertEquals("饮品", tea.category)

        assertNull(ExpenseParser.parse("这个键盘大概要多少钱？"))
        assertNull(ExpenseParser.parse("我打算买一本 50 块的书"))

        val cfg = LifeGuardConfig(monthlyBudgetYuan = 1500.0)
        assertEquals(50.0, cfg.remainingDailyAllowance(1000.0, LocalDate.of(2026, 12, 22)), 0.01)
    }
}
