package io.github.devoteeofelysia.companion

import io.github.devoteeofelysia.companion.data.remote.Pricing
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PricingTest {

    @Test
    fun peakHoursFollowUtcWeekdayRule() {
        // 2026-11-06 是周五；02:00 UTC 属于忙时
        assertTrue(Pricing.isPeak(Instant.parse("2026-11-06T02:00:00Z")))
        // 05:00 UTC 落在两段忙时之间
        assertFalse(Pricing.isPeak(Instant.parse("2026-11-06T05:00:00Z")))
        // 08:00 UTC 属于忙时
        assertTrue(Pricing.isPeak(Instant.parse("2026-11-06T08:00:00Z")))
        // 周六全天津贴闲时
        assertFalse(Pricing.isPeak(Instant.parse("2026-11-07T02:00:00Z")))
    }

    @Test
    fun flashOffPeakInputCost() {
        val at = Instant.parse("2026-11-07T12:00:00Z")
        val cost = Pricing.costCny("deepseek-flash", 1_000_000, 0, 0, at)
        assertEquals(0.15 * 7.2, cost, 1e-9)
    }

    @Test
    fun cacheHitIsCheaper() {
        val at = Instant.parse("2026-11-07T12:00:00Z")
        val full = Pricing.costCny("deepseek-flash", 1_000_000, 0, 0, at)
        val cached = Pricing.costCny("deepseek-flash", 1_000_000, 1_000_000, 0, at)
        assertTrue(cached < full)
    }
}
