package io.github.devoteeofelysia.companion.study

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ForegroundTrackerTest {

    @Test
    fun staysTrackedAcrossEmptyPollsAfter10Seconds() {
        val tracker = ForegroundTracker()
        val t0 = 1_000_000L

        // 用户打开了抖音
        val pkg1 = tracker.updateForeground(
            events = listOf(UsageEventSample("com.ss.android.ugc.aweme", true, false, t0)),
            fallbackPackage = null,
            nowMs = t0,
        )
        assertEquals("com.ss.android.ugc.aweme", pkg1)

        // 20 分钟后期间没有新的 UsageEvents（用户一直停留在同一页面），依然能保持识别并触发超时提醒
        val t20m = t0 + 20 * 60_000L
        val pkg2 = tracker.updateForeground(events = emptyList(), fallbackPackage = null, nowMs = t20m)
        assertEquals("com.ss.android.ugc.aweme", pkg2)

        val outSms = tracker.evaluate(
            pkg = pkg2,
            selfPackage = "io.github.devoteeofelysia.companion",
            isSystemAllowed = false,
            blockedPackages = emptySet(),
            whitelistPackages = emptySet(),
            sameAppLimitMinutes = 15,
            overstayAutoBlock = true,
            nowMs = t20m,
        )
        assertEquals(TrackVerdict.SEND_OVERSTAY_SMS, outSms.verdict)
        assertEquals(20, outSms.stayedMinutes)

        // 再过 5 分钟后自动升级拦截
        val t25m = t20m + 5 * 60_000L
        val outBlock = tracker.evaluate(
            pkg = pkg2,
            selfPackage = "io.github.devoteeofelysia.companion",
            isSystemAllowed = false,
            blockedPackages = emptySet(),
            whitelistPackages = emptySet(),
            sameAppLimitMinutes = 15,
            overstayAutoBlock = true,
            nowMs = t25m,
        )
        assertEquals(TrackVerdict.BLOCK_OVERSTAY, outBlock.verdict)
    }

    @Test
    fun blacklistBlocksImmediatelyAndWhitelistNeverTriggers() {
        val tracker = ForegroundTracker()
        val t0 = 2_000_000L

        val blockedPkg = tracker.updateForeground(
            events = listOf(UsageEventSample("com.game.bad", true, false, t0)),
            fallbackPackage = null,
            nowMs = t0,
        )
        val out1 = tracker.evaluate(
            pkg = blockedPkg,
            selfPackage = "io.github.devoteeofelysia.companion",
            isSystemAllowed = false,
            blockedPackages = setOf("com.game.bad"),
            whitelistPackages = setOf("com.study.good"),
            sameAppLimitMinutes = 10,
            overstayAutoBlock = true,
            nowMs = t0 + 1_000L,
        )
        assertEquals(TrackVerdict.BLOCK_BLACKLIST, out1.verdict)

        val whitePkg = tracker.updateForeground(
            events = listOf(UsageEventSample("com.study.good", true, false, t0 + 5_000L)),
            fallbackPackage = null,
            nowMs = t0 + 5_000L,
        )
        val out2 = tracker.evaluate(
            pkg = whitePkg,
            selfPackage = "io.github.devoteeofelysia.companion",
            isSystemAllowed = false,
            blockedPackages = setOf("com.game.bad"),
            whitelistPackages = setOf("com.study.good"),
            sameAppLimitMinutes = 10,
            overstayAutoBlock = true,
            nowMs = t0 + 90 * 60_000L,
        )
        assertEquals(TrackVerdict.NONE, out2.verdict)
    }

    @Test
    fun screenOffResetsOverstayTimer() {
        val tracker = ForegroundTracker()
        val t0 = 3_000_000L
        tracker.updateForeground(
            events = listOf(UsageEventSample("com.video.app", true, false, t0)),
            fallbackPackage = null,
            nowMs = t0,
        )
        tracker.onScreenOff()
        assertNull(tracker.activePackage)

        // 息屏 40 分钟后解锁，使用 fallback 兜底包名应从此刻重新计时，不误判超时
        val t40m = t0 + 40 * 60_000L
        val pkg = tracker.updateForeground(
            events = emptyList(),
            fallbackPackage = "com.video.app",
            nowMs = t40m,
        )
        assertEquals("com.video.app", pkg)
        val out = tracker.evaluate(
            pkg = pkg,
            selfPackage = "io.github.devoteeofelysia.companion",
            isSystemAllowed = false,
            blockedPackages = emptySet(),
            whitelistPackages = emptySet(),
            sameAppLimitMinutes = 15,
            overstayAutoBlock = true,
            nowMs = t40m + 30_000L,
        )
        assertEquals(TrackVerdict.NONE, out.verdict)
    }
}
