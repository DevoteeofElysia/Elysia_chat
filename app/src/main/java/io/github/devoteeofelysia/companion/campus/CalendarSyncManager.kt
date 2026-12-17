package io.github.devoteeofelysia.companion.campus

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import io.github.devoteeofelysia.companion.data.db.CourseDao
import io.github.devoteeofelysia.companion.data.db.CourseEntity
import io.github.devoteeofelysia.companion.data.db.DdlDao
import io.github.devoteeofelysia.companion.data.db.DdlEntity
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.TimeZone

data class SystemCalendarInfo(
    val id: Long,
    val displayName: String,
    val accountName: String,
    val isCourseCalendar: Boolean,
)

/**
 * 手机自带系统日历双向协同（基于 Android 标准 CalendarContract）：
 * - 流光日程 DDL：新增/修改/勾选完成/删除自动同步到手机系统日历，支持一键导入近期日程；
 * - 时光课表：支持直接读取手机系统日历里的「大学课程 / 课程表」专属日历，一键搬运课表并自动匹配作息时间。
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

    fun hasReadPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
            PackageManager.PERMISSION_GRANTED

    /** 列出手机里的所有系统日历，优先把「大学课程 / 课程表 / Course」排在第一位。 */
    fun listCalendars(context: Context): List<SystemCalendarInfo> {
        if (!hasReadPermission(context)) return emptyList()
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.ACCOUNT_NAME,
        )
        val result = mutableListOf<SystemCalendarInfo>()
        runCatching {
            context.contentResolver.query(
                CalendarContract.Calendars.CONTENT_URI,
                projection,
                null,
                null,
                null,
            )?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    val display = c.getString(1)?.trim().orEmpty().ifBlank { "日历 #$id" }
                    val account = c.getString(2)?.trim().orEmpty()
                    val combined = "$display $account".lowercase()
                    val isCourse = combined.contains("课程") || combined.contains("课表") ||
                        combined.contains("course") || combined.contains("class")
                    result += SystemCalendarInfo(
                        id = id,
                        displayName = display,
                        accountName = account,
                        isCourseCalendar = isCourse,
                    )
                }
            }
        }
        return result.sortedByDescending { it.isCourseCalendar }
    }

    /**
     * 从指定系统日历（如 vivo 自带的「大学课程」）一键导入本周课程到「时光课表」。
     * - 优先查询本周（周一~周日）展开后的 CalendarContract.Instances，自动跳过已结课的历史周次；
     * - 若本周无课（如考试周/假期），自动回退读取该日历下所有循环课程事件并解析 BYDAY 与 DURATION；
     * - 自动识别 08:30 / 08:00 作息预设，并给同一门课分配统一水晶色块。
     */
    suspend fun importTimetableFromCalendar(
        context: Context,
        calendarId: Long,
        courseDao: CourseDao,
        campusPrefs: CampusPrefs,
        replaceExisting: Boolean = true,
    ): Int {
        if (!hasReadPermission(context)) return 0
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now()
        val monday = today.with(DayOfWeek.MONDAY)
        val weekStartMs = monday.atStartOfDay(zone).toInstant().toEpochMilli()
        val weekEndMs = monday.plusDays(7).atStartOfDay(zone).toInstant().toEpochMilli() - 1L

        data class RawSlot(
            val name: String,
            val location: String,
            val dow: Int,
            val startH: Int,
            val startM: Int,
            val endH: Int,
            val endM: Int,
        )

        val collected = mutableListOf<RawSlot>()

        // 策略 1：查询本周已展开的日历实例（精准匹配 BYWEEKNO，自动过滤已结课课程）
        runCatching {
            val uriBuilder = CalendarContract.Instances.CONTENT_URI.buildUpon()
            ContentUris.appendId(uriBuilder, weekStartMs)
            ContentUris.appendId(uriBuilder, weekEndMs)
            val projection = arrayOf(
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.EVENT_LOCATION,
                CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.END,
                CalendarContract.Instances.CALENDAR_ID,
                CalendarContract.Instances.ALL_DAY,
            )
            context.contentResolver.query(
                uriBuilder.build(),
                projection,
                "${CalendarContract.Instances.CALENDAR_ID} = ?",
                arrayOf(calendarId.toString()),
                "${CalendarContract.Instances.BEGIN} ASC",
            )?.use { c ->
                while (c.moveToNext()) {
                    val title = c.getString(0)?.trim().orEmpty()
                    val loc = c.getString(1)?.trim().orEmpty()
                    val begin = c.getLong(2)
                    val end = c.getLong(3)
                    val allDay = c.getInt(5) == 1
                    if (title.isBlank() || allDay || end <= begin) continue
                    val startZ = Instant.ofEpochMilli(begin).atZone(zone)
                    val endZ = Instant.ofEpochMilli(end).atZone(zone)
                    collected += RawSlot(
                        name = title,
                        location = loc,
                        dow = startZ.dayOfWeek.value,
                        startH = startZ.hour,
                        startM = startZ.minute,
                        endH = endZ.hour,
                        endM = endZ.minute,
                    )
                }
            }
        }

        // 策略 2：若本周为空（如假期），回退读取该日历下全部事件（解析 duration 如 P6000S & BYDAY）
        if (collected.isEmpty()) {
            runCatching {
                val projection = arrayOf(
                    CalendarContract.Events.TITLE,
                    CalendarContract.Events.EVENT_LOCATION,
                    CalendarContract.Events.DTSTART,
                    CalendarContract.Events.DTEND,
                    CalendarContract.Events.DURATION,
                    CalendarContract.Events.RRULE,
                )
                context.contentResolver.query(
                    CalendarContract.Events.CONTENT_URI,
                    projection,
                    "${CalendarContract.Events.CALENDAR_ID} = ? AND ${CalendarContract.Events.DELETED} = 0",
                    arrayOf(calendarId.toString()),
                    null,
                )?.use { c ->
                    while (c.moveToNext()) {
                        val title = c.getString(0)?.trim().orEmpty()
                        val loc = c.getString(1)?.trim().orEmpty()
                        val dtStart = c.getLong(2)
                        val dtEnd = if (c.isNull(3)) 0L else c.getLong(3)
                        val durStr = c.getString(4)?.trim().orEmpty()
                        val rrule = c.getString(5)?.trim().orEmpty()
                        if (title.isBlank() || dtStart <= 0L) continue
                        val endMs = when {
                            dtEnd > dtStart -> dtEnd
                            durStr.isNotEmpty() -> dtStart + parseRfcDurationMillis(durStr)
                            else -> dtStart + 90 * 60_000L
                        }
                        val startZ = Instant.ofEpochMilli(dtStart).atZone(zone)
                        val endZ = Instant.ofEpochMilli(endMs).atZone(zone)
                        val byDays = parseByDayList(rrule).ifEmpty { listOf(startZ.dayOfWeek.value) }
                        byDays.forEach { d ->
                            collected += RawSlot(
                                name = title,
                                location = loc,
                                dow = d,
                                startH = startZ.hour,
                                startM = startZ.minute,
                                endH = endZ.hour,
                                endM = endZ.minute,
                            )
                        }
                    }
                }
            }
        }

        if (collected.isEmpty()) return 0

        // 自动校准作息表：若检测到 08:30 开课或 12:10 下课，自动套用 08:30 预设；若是 08:00 则套用 08:00 预设
        val has0830 = collected.any { (it.startH == 8 && it.startM == 30) || (it.endH == 12 && it.endM == 10) }
        val has0800 = collected.any { (it.startH == 8 && it.startM == 0) || (it.endH == 11 && it.endM == 50) }
        if (has0830) {
            campusPrefs.setPeriods(CampusPrefs.PRESET_0830)
        } else if (has0800) {
            campusPrefs.setPeriods(CampusPrefs.PRESET_0800)
        }
        val activePeriods = campusPrefs.config.value.periods

        // 按 (星期, 开始分钟, 课程名) 去重，并为每门不同课程分配稳定水晶配色
        val unique = collected.distinctBy { Triple(it.dow, it.startH * 60 + it.startM, it.name) }
        val colorByCourse = LinkedHashMap<String, Int>()
        var nextColor = 0

        if (replaceExisting) {
            courseDao.listAll().forEach { CampusAlarmScheduler.cancelCourse(context, it.id) }
            courseDao.clearAll()
        }

        val cfg = campusPrefs.config.value
        var imported = 0
        unique.forEach { slot ->
            val colorIdx = colorByCourse.getOrPut(slot.name) {
                val c = nextColor % 5
                nextColor++
                c
            }
            val (sp, ep) = CampusPrefs.matchPeriodRange(
                slot.startH, slot.startM, slot.endH, slot.endM, activePeriods
            )
            // 把日历里真实的上下课时钟同步写回左侧节次时间栏，确保任何学校的作息都精准一致
            campusPrefs.syncPeriodsFromCourse(sp, ep, slot.startH, slot.startM, slot.endH, slot.endM)
            val id = courseDao.insert(
                CourseEntity(
                    name = slot.name,
                    location = slot.location,
                    dayOfWeek = slot.dow,
                    startPeriod = sp,
                    endPeriod = ep,
                    startHour = slot.startH,
                    startMinute = slot.startM,
                    endHour = slot.endH,
                    endMinute = slot.endM,
                    weekParity = 0,
                    colorIndex = colorIdx,
                )
            )
            courseDao.byId(id)?.let { saved ->
                CampusAlarmScheduler.scheduleCourse(
                    context, saved, cfg.preClassReminderMinutes, cfg.classAutoStudyLock
                )
            }
            imported++
        }
        return imported
    }

    internal fun parseRfcDurationMillis(dur: String): Long {
        val secMatch = Regex("(\\d+)S").find(dur)?.groupValues?.get(1)?.toLongOrNull()
        val minMatch = Regex("(\\d+)M").find(dur)?.groupValues?.get(1)?.toLongOrNull()
        val hrMatch = Regex("(\\d+)H").find(dur)?.groupValues?.get(1)?.toLongOrNull()
        val totalMs = (hrMatch ?: 0L) * 3_600_000L + (minMatch ?: 0L) * 60_000L + (secMatch ?: 0L) * 1_000L
        return if (totalMs > 0L) totalMs else 90 * 60_000L
    }

    internal fun parseByDayList(rrule: String): List<Int> {
        val m = Regex("BYDAY=([A-Z,]+)").find(rrule)?.groupValues?.get(1) ?: return emptyList()
        return m.split(",").mapNotNull { code ->
            when (code.trim()) {
                "MO" -> 1
                "TU" -> 2
                "WE" -> 3
                "TH" -> 4
                "FR" -> 5
                "SA" -> 6
                "SU" -> 7
                else -> null
            }
        }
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
            append("由「Eternal」自动同步的流光日程 ♪")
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

    /** 一键从手机自带系统日历导入未来 [daysAhead] 天内的日程到流光日程（自动跳过课程表日历）。 */
    suspend fun importUpcomingEvents(
        context: Context,
        ddlDao: DdlDao,
        daysAhead: Int = 30,
    ): Int {
        if (!hasPermissions(context)) return 0
        val courseCalIds = listCalendars(context).filter { it.isCourseCalendar }.map { it.id }.toSet()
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
            CalendarContract.Instances.CALENDAR_ID,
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
                    val calId = c.getLong(6)

                    if (calId in courseCalIds) continue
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
