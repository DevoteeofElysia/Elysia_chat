package io.github.devoteeofelysia.companion.campus

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import io.github.devoteeofelysia.companion.data.db.DdlDao
import io.github.devoteeofelysia.companion.data.db.DdlEntity
import java.util.TimeZone

/**
 * 手机自带系统日历双向协同（基于 Android 标准 CalendarContract）：
 * - 新增/修改/勾选完成/删除 DDL 自动同步到手机系统日历；
 * - 支持一键从手机自带日历导入未来 30 天的日程到爱莉 DDL 看板。
 */
object CalendarSyncManager {

    private const val DDL_PREFIX = "[DDL] "
    private const val DONE_PREFIX = "[已完成✓] "

    fun hasPermissions(context: Context): Boolean {
        val read = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
            PackageManager.PERMISSION_GRANTED
        val write = ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR) ==
            PackageManager.PERMISSION_GRANTED
        return read && write
    }

    /** 优先挑选系统可见且可写的主日历。 */
    fun findWritableCalendarId(context: Context): Long? {
        if (!hasPermissions(context)) return null
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.IS_PRIMARY,
            CalendarContract.Calendars.VISIBLE,
            CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL,
        )
        val selection = "${CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL} >= ?"
        val selectionArgs = arrayOf(CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR.toString())

        var bestId: Long? = null
        var bestScore = -1
        runCatching {
            context.contentResolver.query(
                CalendarContract.Calendars.CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                null,
            )?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    val primary = c.getInt(1)
                    val visible = c.getInt(2)
                    val level = c.getInt(3)
                    val score = (if (primary == 1) 10 else 0) +
                        (if (visible == 1) 5 else 0) +
                        (if (level >= CalendarContract.Calendars.CAL_ACCESS_OWNER) 3 else 0)
                    if (score > bestScore) {
                        bestScore = score
                        bestId = id
                    }
                }
            }
        }
        return bestId
    }

    /** 写入或更新 DDL 到系统日历，返回系统日历 Event ID。 */
    fun upsertDdlToCalendar(context: Context, ddl: DdlEntity): Long? {
        if (!hasPermissions(context)) return ddl.calendarEventId
        val cr = context.contentResolver
        val eventTitle = (if (ddl.done) DONE_PREFIX else DDL_PREFIX) + ddl.title
        val desc = buildString {
            if (ddl.course.isNotBlank()) append("课程/分类：${ddl.course}\n")
            append("由「爱莉希雅 · 陪伴」自动同步的学业 DDL ♪")
        }
        val startMillis = (ddl.dueAt - 30 * 60_000L).coerceAtLeast(System.currentTimeMillis() - 86_400_000L)
        val endMillis = ddl.dueAt

        val existingId = ddl.calendarEventId
        if (existingId != null && existingId > 0L) {
            val values = ContentValues().apply {
                put(CalendarContract.Events.TITLE, eventTitle)
                put(CalendarContract.Events.DESCRIPTION, desc)
                put(CalendarContract.Events.DTSTART, startMillis)
                put(CalendarContract.Events.DTEND, endMillis)
                put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
            }
            val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, existingId)
            val rows = runCatching { cr.update(uri, values, null, null) }.getOrDefault(0)
            if (rows > 0) return existingId
        }

        val calId = findWritableCalendarId(context) ?: return existingId
        val insertValues = ContentValues().apply {
            put(CalendarContract.Events.CALENDAR_ID, calId)
            put(CalendarContract.Events.TITLE, eventTitle)
            put(CalendarContract.Events.DESCRIPTION, desc)
            put(CalendarContract.Events.DTSTART, startMillis)
            put(CalendarContract.Events.DTEND, endMillis)
            put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
            put(CalendarContract.Events.HAS_ALARM, 1)
        }
        val insertedUri = runCatching {
            cr.insert(CalendarContract.Events.CONTENT_URI, insertValues)
        }.getOrNull() ?: return existingId
        val newId = insertedUri.lastPathSegment?.toLongOrNull() ?: return existingId

        // 同步写入系统日历提醒（截止前 3 小时 & 30 分钟）
        listOf(180, 30).forEach { mins ->
            runCatching {
                val rem = ContentValues().apply {
                    put(CalendarContract.Reminders.EVENT_ID, newId)
                    put(CalendarContract.Reminders.MINUTES, mins)
                    put(CalendarContract.Reminders.METHOD, CalendarContract.Reminders.METHOD_ALERT)
                }
                cr.insert(CalendarContract.Reminders.CONTENT_URI, rem)
            }
        }
        return newId
    }

    fun deleteFromCalendar(context: Context, eventId: Long?) {
        if (eventId == null || eventId <= 0L || !hasPermissions(context)) return
        runCatching {
            val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId)
            context.contentResolver.delete(uri, null, null)
        }
    }

    /** 一键从手机自带系统日历导入未来 [daysAhead] 天内的日程到爱莉 DDL 看板。 */
    suspend fun importUpcomingEvents(
        context: Context,
        ddlDao: DdlDao,
        daysAhead: Int = 30,
    ): Int {
        if (!hasPermissions(context)) return 0
        val now = System.currentTimeMillis()
        val end = now + daysAhead * 86_400_000L
        val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(builder, now)
        ContentUris.appendId(builder, end)

        val projection = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.EVENT_LOCATION,
            CalendarContract.Instances.ALL_DAY,
        )

        var imported = 0
        val seenEventIds = HashSet<Long>()
        runCatching {
            context.contentResolver.query(
                builder.build(),
                projection,
                null,
                null,
                "${CalendarContract.Instances.BEGIN} ASC",
            )?.use { c ->
                while (c.moveToNext() && imported < 40) {
                    val eventId = c.getLong(0)
                    val title = c.getString(1)?.trim().orEmpty()
                    val begin = c.getLong(2)
                    val evEnd = c.getLong(3)
                    val loc = c.getString(4)?.trim().orEmpty()
                    val allDay = c.getInt(5) == 1

                    if (title.isBlank() || eventId in seenEventIds) continue
                    if (title.startsWith(DDL_PREFIX) || title.startsWith(DONE_PREFIX)) continue
                    seenEventIds.add(eventId)

                    val existing = ddlDao.byCalendarEventId(eventId)
                    if (existing != null) continue

                    val dueAt = if (allDay) begin else (if (evEnd > begin) evEnd else begin)
                    if (dueAt < now) continue

                    val insertedId = ddlDao.insert(
                        DdlEntity(
                            title = title,
                            course = loc.ifBlank { "手机日历" },
                            dueAt = dueAt,
                            done = false,
                            calendarEventId = eventId,
                            source = "calendar",
                        )
                    )
                    val entity = ddlDao.byId(insertedId)
                    if (entity != null) {
                        CampusAlarmScheduler.scheduleDdl(context, entity)
                    }
                    imported++
                }
            }
        }
        return imported
    }
}
