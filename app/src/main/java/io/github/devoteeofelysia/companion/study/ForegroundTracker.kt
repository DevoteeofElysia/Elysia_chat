package io.github.devoteeofelysia.companion.study

/**
 * 乐土自习室前台应用追踪与超时判定纯逻辑状态机（独立可单测）：
 * 解决 UsageStatsManager.queryEvents 仅查 10 秒导致持续停留在同一应用超过 10 秒后返回 null 的漏检 Bug。
 */
data class UsageEventSample(
    val packageName: String,
    val isResumed: Boolean,
    val isPausedOrStopped: Boolean,
    val timestamp: Long,
)

enum class TrackVerdict {
    NONE,
    BLOCK_BLACKLIST,
    SEND_OVERSTAY_SMS,
    BLOCK_OVERSTAY,
}

data class TrackOutcome(
    val verdict: TrackVerdict = TrackVerdict.NONE,
    val activePackage: String? = null,
    val stayedMinutes: Int = 0,
)

class ForegroundTracker {
    var activePackage: String? = null
        private set
    var activeSinceMs: Long = 0L
        private set
    var overstaySmsSent: Boolean = false
        private set
    var lastEventTimestampMs: Long = 0L
        private set

    fun reset() {
        activePackage = null
        activeSinceMs = 0L
        overstaySmsSent = false
    }

    /** 锁屏时暂停停留计时，避免息屏时长误算成刷手机超时。 */
    fun onScreenOff() {
        activePackage = null
        activeSinceMs = 0L
        overstaySmsSent = false
    }

    /**
     * 消费按时间升序排列的 UsageEvents 增量，并结合可选的宽窗口兜底包名（服务刚被拉起时）
     * 返回当前真正停留在前台的应用包名。
     */
    fun updateForeground(
        events: List<UsageEventSample>,
        fallbackPackage: String?,
        nowMs: Long,
    ): String? {
        var current = activePackage
        for (ev in events) {
            if (ev.timestamp < lastEventTimestampMs) continue
            lastEventTimestampMs = ev.timestamp
            if (ev.isResumed) {
                current = ev.packageName
            } else if (ev.isPausedOrStopped && ev.packageName == current) {
                // 仅在没有紧随其后的 RESUMED 时清空，防止短暂过渡丢失
                current = null
            }
        }
        if (current == null && !fallbackPackage.isNullOrBlank()) {
            current = fallbackPackage
        }
        if (current != activePackage) {
            activePackage = current
            activeSinceMs = if (current != null) nowMs else 0L
            overstaySmsSent = false
        }
        return activePackage
    }

    /** 根据黑白名单与停留时长上限，判定本次轮询是否需要拦截或发仿短信提醒。 */
    fun evaluate(
        pkg: String?,
        selfPackage: String,
        isSystemAllowed: Boolean,
        blockedPackages: Set<String>,
        whitelistPackages: Set<String>,
        sameAppLimitMinutes: Int,
        overstayAutoBlock: Boolean,
        nowMs: Long,
    ): TrackOutcome {
        if (pkg.isNullOrBlank() || pkg == selfPackage || isSystemAllowed) {
            if (pkg != null && (pkg == selfPackage || isSystemAllowed)) {
                // 切回爱莉或桌面时重置计时
                activeSinceMs = nowMs
                overstaySmsSent = false
            }
            return TrackOutcome(TrackVerdict.NONE, pkg, 0)
        }

        if (pkg in blockedPackages) {
            return TrackOutcome(TrackVerdict.BLOCK_BLACKLIST, pkg, 0)
        }

        if (pkg in whitelistPackages) {
            activeSinceMs = nowMs
            overstaySmsSent = false
            return TrackOutcome(TrackVerdict.NONE, pkg, 0)
        }

        if (activeSinceMs <= 0L) activeSinceMs = nowMs
        val stayedMin = ((nowMs - activeSinceMs) / 60_000L).toInt().coerceAtLeast(0)
        val limit = sameAppLimitMinutes.coerceAtLeast(1)

        if (!overstaySmsSent && stayedMin >= limit) {
            overstaySmsSent = true
            return TrackOutcome(TrackVerdict.SEND_OVERSTAY_SMS, pkg, stayedMin)
        }
        if (overstayAutoBlock && overstaySmsSent && stayedMin >= limit + 5) {
            return TrackOutcome(TrackVerdict.BLOCK_OVERSTAY, pkg, stayedMin)
        }
        return TrackOutcome(TrackVerdict.NONE, pkg, stayedMin)
    }
}
