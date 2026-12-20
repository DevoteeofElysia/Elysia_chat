package io.github.devoteeofelysia.companion.garden

import android.content.Context
import io.github.devoteeofelysia.companion.data.db.ElysiaLetterDao
import io.github.devoteeofelysia.companion.data.db.ElysiaLetterEntity
import io.github.devoteeofelysia.companion.data.db.SpecialDayDao
import io.github.devoteeofelysia.companion.data.db.SpecialDayEntity
import io.github.devoteeofelysia.companion.exact.ExactAlarmScheduler
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * 飞花庭院精准提醒调度器（系统级 AlarmManager，不打开应用也准点生效）：
 * - 时光信解封日 09:00 精准唤醒提醒拆封；
 * - 重要约定/纪念日当天 08:30 精准唤醒送上祝福（每年循环的纪念日自动重排下一年）。
 */
object GardenAlarmScheduler {

    /** 首次运行时静默写入爱莉希雅官方生日（11 月 11 日），绝不重复插入。 */
    suspend fun ensureBuiltinSpecialDays(dao: SpecialDayDao) {
        if (dao.countBuiltin() > 0) return
        dao.insert(
            SpecialDayEntity(
                title = "爱莉希雅的生日 ♪",
                dateIso = "2000-11-11",
                repeatYearly = true,
                iconTag = "✿",
                note = "粉色妖精小姐的特别日子，记得准备一句最真挚的祝福哦。",
                remindEnabled = true,
                isBuiltin = true,
            )
        )
    }

    fun scheduleCapsuleUnlock(context: Context, letter: ElysiaLetterEntity) {
        if (letter.id <= 0L) return
        val intent = ExactAlarmScheduler.buildReceiverIntent(
            context = context,
            kind = ExactAlarmScheduler.KIND_CAPSULE_UNLOCK,
            id = letter.id,
        )
        if (letter.opened || letter.unlockAt <= System.currentTimeMillis()) {
            ExactAlarmScheduler.cancel(context, ExactAlarmScheduler.reqCapsuleUnlock(letter.id), intent)
            return
        }
        ExactAlarmScheduler.scheduleExactIdle(
            context = context,
            requestCode = ExactAlarmScheduler.reqCapsuleUnlock(letter.id),
            triggerAtMillis = letter.unlockAt,
            receiverIntent = intent,
        )
    }

    fun cancelCapsuleUnlock(context: Context, letterId: Long) {
        if (letterId <= 0L) return
        val intent = ExactAlarmScheduler.buildReceiverIntent(
            context = context,
            kind = ExactAlarmScheduler.KIND_CAPSULE_UNLOCK,
            id = letterId,
        )
        ExactAlarmScheduler.cancel(context, ExactAlarmScheduler.reqCapsuleUnlock(letterId), intent)
    }

    fun scheduleSpecialDay(context: Context, day: SpecialDayEntity) {
        if (day.id <= 0L) return
        val intent = ExactAlarmScheduler.buildReceiverIntent(
            context = context,
            kind = ExactAlarmScheduler.KIND_SPECIAL_DAY,
            id = day.id,
        )
        if (!day.remindEnabled) {
            ExactAlarmScheduler.cancel(context, ExactAlarmScheduler.reqSpecialDay(day.id), intent)
            return
        }
        val now = LocalDateTime.now()
        val status = GardenLogic.evaluateSpecialDay(day, now.toLocalDate())
        if (status.isPastOnce) {
            ExactAlarmScheduler.cancel(context, ExactAlarmScheduler.reqSpecialDay(day.id), intent)
            return
        }
        var triggerDt = LocalDateTime.of(status.targetDate, LocalTime.of(8, 30))
        if (!triggerDt.isAfter(now)) {
            if (!day.repeatYearly) {
                ExactAlarmScheduler.cancel(context, ExactAlarmScheduler.reqSpecialDay(day.id), intent)
                return
            }
            val nextYearTarget = GardenLogic.safeDateInYear(
                status.targetDate.year + 1,
                status.targetDate.monthValue,
                status.targetDate.dayOfMonth,
            )
            triggerDt = LocalDateTime.of(nextYearTarget, LocalTime.of(8, 30))
        }
        val triggerMs = triggerDt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        ExactAlarmScheduler.scheduleExactIdle(
            context = context,
            requestCode = ExactAlarmScheduler.reqSpecialDay(day.id),
            triggerAtMillis = triggerMs,
            receiverIntent = intent,
        )
    }

    fun cancelSpecialDay(context: Context, dayId: Long) {
        if (dayId <= 0L) return
        val intent = ExactAlarmScheduler.buildReceiverIntent(
            context = context,
            kind = ExactAlarmScheduler.KIND_SPECIAL_DAY,
            id = dayId,
        )
        ExactAlarmScheduler.cancel(context, ExactAlarmScheduler.reqSpecialDay(dayId), intent)
    }

    suspend fun rescheduleAll(
        context: Context,
        letterDao: ElysiaLetterDao,
        specialDayDao: SpecialDayDao,
    ) {
        ensureBuiltinSpecialDays(specialDayDao)
        val now = System.currentTimeMillis()
        letterDao.listLockedFuture(now).forEach { scheduleCapsuleUnlock(context, it) }
        specialDayDao.listAll().forEach { scheduleSpecialDay(context, it) }
    }
}
