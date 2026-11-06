package io.github.devoteeofelysia.companion.data.memory

import io.github.devoteeofelysia.companion.data.db.SummaryWindowDao
import io.github.devoteeofelysia.companion.data.db.SummaryWindowEntity
import java.util.UUID

/**
 * 固定 60 分钟窗口：从窗口内第一条消息起算，中间断开也计入同一窗口。
 */
class WindowManager(private val windowDao: SummaryWindowDao) {

    suspend fun windowFor(now: Long): SummaryWindowEntity {
        val open = windowDao.openWindow()
        if (open != null && now < open.windowEnd) return open
        if (open != null) windowDao.setStatus(open.id, "closed")

        val window = SummaryWindowEntity(
            id = UUID.randomUUID().toString(),
            windowStart = now,
            windowEnd = now + WINDOW_MILLIS,
            status = "open",
            messageCount = 0,
            lastMessageAt = null,
            createdAt = now,
        )
        windowDao.insert(window)
        return window
    }

    suspend fun touch(windowId: String, now: Long) {
        windowDao.touch(windowId, now)
    }

    /** 把已经过期的 open 窗口关掉，等摘要任务补生成。 */
    suspend fun closeExpired(now: Long = System.currentTimeMillis()): Int {
        val open = windowDao.openWindow() ?: return 0
        if (open.windowEnd <= now) {
            windowDao.setStatus(open.id, "closed")
            return 1
        }
        return 0
    }

    /** 仅调试用：不管时间，直接把当前窗口关掉。 */
    suspend fun forceCloseCurrent(): Boolean {
        val open = windowDao.openWindow() ?: return false
        windowDao.setStatus(open.id, "closed")
        return true
    }

    companion object {
        const val WINDOW_MILLIS = 60L * 60 * 1000
    }
}
