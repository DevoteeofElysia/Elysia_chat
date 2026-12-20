package io.github.devoteeofelysia.companion.garden

import io.github.devoteeofelysia.companion.data.db.SpecialDayEntity
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GardenLogicTest {

    @Test
    fun dailyPetalIsDeterministicAndClean() {
        val d1 = LocalDate.of(2026, 12, 20)
        val p1 = GardenLogic.petalForDate(d1)
        val p2 = GardenLogic.petalForDate(d1)
        assertEquals(p1.id, p2.id)

        // 严格自查：全量飞花签与花瓣点评绝不含违和表情或低龄油腻叠词
        GardenLogic.DAILY_PETALS.forEach { slip ->
            val joined = slip.flowerName + slip.keyword + slip.smallJoy + slip.elysiaWhisper
            assertFalse("Forbidden emoji found", joined.contains("\uD83E\uDD2B"))
            assertFalse("Forbidden cheesy phrase", joined.contains("吃饱饱") || joined.contains("睡觉觉"))
        }
        val remark = GardenLogic.formatElysiaPickRemark("热腾腾面食", 42)
        assertTrue(remark.contains("热腾腾面食"))
        assertFalse(remark.contains("\uD83E\uDD2B"))
    }

    @Test
    fun daysSinceMetStartsAtDayOne() {
        val met = LocalDate.of(2026, 12, 20)
        assertEquals(1L, GardenLogic.daysSinceMet(met, met))
        assertEquals(11L, GardenLogic.daysSinceMet(met, LocalDate.of(2026, 12, 30)))
        // 即使系统时钟回拨也不返回 <= 0
        assertEquals(1L, GardenLogic.daysSinceMet(met, LocalDate.of(2026, 12, 1)))
    }

    @Test
    fun specialDayCountdownHandlesTodayWrapAndLeapDay() {
        val today = LocalDate.of(2026, 12, 20)

        // 1. 爱莉生日 11-11 在 12-20 之后应自动滚动到 2027-11-11
        val elysiaBday = SpecialDayEntity(
            id = 1,
            title = "爱莉希雅的生日 ♪",
            dateIso = "2000-11-11",
            repeatYearly = true,
            isBuiltin = true,
        )
        val bdayStatus = GardenLogic.evaluateSpecialDay(elysiaBday, today)
        assertEquals(LocalDate.of(2027, 11, 11), bdayStatus.targetDate)
        assertFalse(bdayStatus.isToday)
        assertEquals(326L, bdayStatus.daysUntil)

        // 2. 就是今天
        val todayEvent = SpecialDayEntity(
            id = 2,
            title = "冬至约定",
            dateIso = "2026-12-20",
            repeatYearly = false,
        )
        val todayStatus = GardenLogic.evaluateSpecialDay(todayEvent, today)
        assertTrue(todayStatus.isToday)
        assertEquals(0L, todayStatus.daysUntil)

        // 3. 闰年 2 月 29 日在平年 2027 应安全落到 2027-02-28 不抛异常
        val leapEvent = SpecialDayEntity(
            id = 3,
            title = "闰日特别纪念",
            dateIso = "2024-02-29",
            repeatYearly = true,
        )
        val leapStatus = GardenLogic.evaluateSpecialDay(leapEvent, today)
        assertEquals(LocalDate.of(2027, 2, 28), leapStatus.targetDate)
        assertEquals(70L, leapStatus.daysUntil)

        // 4. 排序：今天最前，未来最近次之，已过期单次最后
        val pastOnce = SpecialDayEntity(
            id = 4,
            title = "已结束期中",
            dateIso = "2026-11-01",
            repeatYearly = false,
        )
        val sorted = GardenLogic.sortSpecialDays(listOf(pastOnce, elysiaBday, leapEvent, todayEvent), today)
        assertEquals(listOf(2L, 3L, 1L, 4L), sorted.map { it.entity.id })
    }
}
