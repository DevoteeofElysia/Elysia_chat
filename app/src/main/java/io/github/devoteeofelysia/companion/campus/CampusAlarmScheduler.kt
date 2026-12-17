package io.github.devoteeofelysia.companion.campus

import android.content.Context
import io.github.devoteeofelysia.companion.data.db.CourseDao
import io.github.devoteeofelysia.companion.data.db.CourseEntity
import io.github.devoteeofelysia.companion.data.db.DdlDao
import io.github.devoteeofelysia.companion.data.db.DdlEntity
import io.github.devoteeofelysia.companion.exact.ExactAlarmScheduler
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/**
 * 为 DDL（截止前 24h / 3h）和课表（课前提醒 + 上课自动开自习室）注册系统级 AlarmManager 精准唤醒。
 */
object CampusAlarmScheduler {

    fun scheduleDdl(context: Context, ddl: DdlEntity) {
        cancelDdl(context, ddl.id)
        if (ddl.done || ddl.alertMode == AlertMode.OFF) return
        val now = System.currentTimeMillis()
        val at24h = ddl.dueAt - 24L * 3_600_000L
        val at3h = ddl.dueAt - 3L * 3_600_000L

        if (!ddl.reminded24h && at24h > now + 5_000L) {
            val intent = ExactAlarmScheduler.buildReceiverIntent(
                context,
                ExactAlarmScheduler.KIND_DDL_24H,
                id = ddl.id,
            )
            ExactAlarmScheduler.scheduleExactIdle(
                context,
                ExactAlarmScheduler.reqDdl24h(ddl.id),
                at24h,
                intent,
            )
        }
        if (!ddl.reminded3h && at3h > now + 5_000L) {
            val intent = ExactAlarmScheduler.buildReceiverIntent(
                context,
                ExactAlarmScheduler.KIND_DDL_3H,
                id = ddl.id,
            )
            ExactAlarmScheduler.scheduleExactIdle(
                context,
                ExactAlarmScheduler.reqDdl3h(ddl.id),
                at3h,
                intent,
            )
        }
        if ((ddl.ringAtDue || ddl.alertMode == AlertMode.RING) && ddl.dueAt > now + 5_000L) {
            val ringIntent = ExactAlarmScheduler.buildReceiverIntent(
                context,
                ExactAlarmScheduler.KIND_DDL_DUE_RING,
                id = ddl.id,
            )
            ExactAlarmScheduler.scheduleAlarmClock(
                context,
                ExactAlarmScheduler.reqDdlDueRing(ddl.id),
                ddl.dueAt,
                ringIntent,
            )
        }
    }

    fun cancelDdl(context: Context, ddlId: Long) {
        ExactAlarmScheduler.cancel(
            context,
            ExactAlarmScheduler.reqDdl24h(ddlId),
            ExactAlarmScheduler.buildReceiverIntent(context, ExactAlarmScheduler.KIND_DDL_24H, id = ddlId),
        )
        ExactAlarmScheduler.cancel(
            context,
            ExactAlarmScheduler.reqDdl3h(ddlId),
            ExactAlarmScheduler.buildReceiverIntent(context, ExactAlarmScheduler.KIND_DDL_3H, id = ddlId),
        )
        ExactAlarmScheduler.cancel(
            context,
            ExactAlarmScheduler.reqDdlDueRing(ddlId),
            ExactAlarmScheduler.buildReceiverIntent(context, ExactAlarmScheduler.KIND_DDL_DUE_RING, id = ddlId),
        )
    }

    fun scheduleCourse(context: Context, course: CourseEntity, preMinutes: Int, autoStudy: Boolean) {
        cancelCourse(context, course.id)
        val nextStart = nextCourseStartMillis(course) ?: return
        val now = System.currentTimeMillis()
        val preAt = nextStart - preMinutes * 60_000L

        if (preAt > now + 5_000L) {
            val preIntent = ExactAlarmScheduler.buildReceiverIntent(
                context,
                ExactAlarmScheduler.KIND_CLASS_PRE,
                id = course.id,
            )
            ExactAlarmScheduler.scheduleExactIdle(
                context,
                ExactAlarmScheduler.reqClassPre(course.id),
                preAt,
                preIntent,
            )
        }

        if (autoStudy && nextStart > now + 5_000L) {
            val lockIntent = ExactAlarmScheduler.buildReceiverIntent(
                context,
                ExactAlarmScheduler.KIND_CLASS_AUTO_STUDY,
                id = course.id,
            )
            ExactAlarmScheduler.scheduleExactIdle(
                context,
                ExactAlarmScheduler.reqClassAutoStudy(course.id),
                nextStart,
                lockIntent,
            )
        }
    }

    fun cancelCourse(context: Context, courseId: Long) {
        ExactAlarmScheduler.cancel(
            context,
            ExactAlarmScheduler.reqClassPre(courseId),
            ExactAlarmScheduler.buildReceiverIntent(context, ExactAlarmScheduler.KIND_CLASS_PRE, id = courseId),
        )
        ExactAlarmScheduler.cancel(
            context,
            ExactAlarmScheduler.reqClassAutoStudy(courseId),
            ExactAlarmScheduler.buildReceiverIntent(context, ExactAlarmScheduler.KIND_CLASS_AUTO_STUDY, id = courseId),
        )
    }

    suspend fun rescheduleAll(
        context: Context,
        ddlDao: DdlDao,
        courseDao: CourseDao,
        prefs: CampusPrefs,
    ) {
        ddlDao.listPending().forEach { scheduleDdl(context, it) }
        val cfg = prefs.config.value
        courseDao.listAll().forEach {
            scheduleCourse(context, it, cfg.preClassReminderMinutes, cfg.classAutoStudyLock)
        }
    }

    fun nextCourseStartMillis(course: CourseEntity, now: LocalDateTime = LocalDateTime.now()): Long? {
        val dow = DayOfWeek.of(course.dayOfWeek.coerceIn(1, 7))
        var targetDate = now.toLocalDate().with(TemporalAdjusters.nextOrSame(dow))
        var target = targetDate.atTime(course.startHour.coerceIn(0, 23), course.startMinute.coerceIn(0, 59))
        if (!target.isAfter(now)) {
            target = target.plusWeeks(1)
        }
        return target.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }
}
