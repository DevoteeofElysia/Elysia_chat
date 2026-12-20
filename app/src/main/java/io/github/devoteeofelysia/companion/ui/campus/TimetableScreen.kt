package io.github.devoteeofelysia.companion.ui.campus

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.devoteeofelysia.companion.CompanionApp
import io.github.devoteeofelysia.companion.campus.AlertMode
import io.github.devoteeofelysia.companion.campus.CalendarSyncManager
import io.github.devoteeofelysia.companion.campus.CampusAlarmScheduler
import io.github.devoteeofelysia.companion.campus.CampusPrefs
import io.github.devoteeofelysia.companion.campus.PeriodTime
import io.github.devoteeofelysia.companion.campus.SystemCalendarInfo
import io.github.devoteeofelysia.companion.data.db.CourseEntity
import io.github.devoteeofelysia.companion.ui.theme.LocalElysiaPalette
import androidx.compose.material3.Switch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class CoursePalette(
    val bgTop: Color,
    val bgBottom: Color,
    val fg: Color,
    val accent: Color,
    val darkBgTop: Color,
    val darkBgBottom: Color,
    val darkFg: Color,
    val label: String,
)

private val COURSE_PALETTES = listOf(
    CoursePalette(
        Color(0xFFFFE1EE), Color(0xFFFBD0E6), Color(0xFF8A2155), Color(0xFFE85E98),
        Color(0xFF4A203A), Color(0xFF391930), Color(0xFFFFCFE4), "樱粉",
    ),
    CoursePalette(
        Color(0xFFEDE4FF), Color(0xFFDFCEFF), Color(0xFF542B8A), Color(0xFF9666E2),
        Color(0xFF312252), Color(0xFF261B42), Color(0xFFE2CEFF), "薰衣草",
    ),
    CoursePalette(
        Color(0xFFE0F2FF), Color(0xFFCCE7FF), Color(0xFF1E5485), Color(0xFF4CA0E8),
        Color(0xFF1A3552), Color(0xFF152940), Color(0xFFC8E7FF), "晴空蓝",
    ),
    CoursePalette(
        Color(0xFFDDF7EE), Color(0xFFC8F0E3), Color(0xFF17624C), Color(0xFF38B48B),
        Color(0xFF163D33), Color(0xFF112F28), Color(0xFFC4F5E4), "薄荷青",
    ),
    CoursePalette(
        Color(0xFFFFECD9), Color(0xFFFFDEC2), Color(0xFF8C4716), Color(0xFFEB8D46),
        Color(0xFF4A2E1A), Color(0xFF3A2314), Color(0xFFFFDFC2), "蜜桃橘",
    ),
)

/**
 * 时光课表（Eternal v1.6.2）：
 * - 真实校园 7×10 水晶矩阵网格课表，完整支持亮色 / 暗色主题；
 * - 支持自定义 10 节作息时间（内置 08:30 早八半 / 12:10 下课 & 08:00 早八预设 + 逐节自定义）；
 * - 支持一键从手机自带系统日历（如 vivo「大学课程」）搬运本周课表并自动匹配作息时间。
 */
@Composable
fun TimetableScreen(
    onBack: () -> Unit,
    embedded: Boolean = false,
    subTabBar: (@Composable () -> Unit)? = null,
) {
    if (!embedded) {
        BackHandler(onBack = onBack)
    }

    val context = LocalContext.current
    val app = context.applicationContext as CompanionApp
    val courseDao = app.container.db.courseDao()
    val campusPrefs = app.container.campusPrefs
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val palette = LocalElysiaPalette.current
    val isDark = palette.isDark

    val courses by courseDao.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    val cfg by campusPrefs.config.collectAsStateWithLifecycle()
    val alertPolicy by app.container.alertPolicy.policy.collectAsStateWithLifecycle()

    var viewMode by remember { mutableIntStateOf(0) } // 0=周格, 1=今日
    var showWeekPicker by remember { mutableStateOf(false) }
    var showBellEditor by remember { mutableStateOf(false) }
    var showAlertSettings by remember { mutableStateOf(false) }
    var showCalendarPicker by remember { mutableStateOf(false) }
    var systemCalendars by remember { mutableStateOf<List<SystemCalendarInfo>>(emptyList()) }
    var editingCourse by remember { mutableStateOf<CourseEntity?>(null) }
    var prefillDay by remember { mutableIntStateOf(LocalDate.now().dayOfWeek.value) }
    var prefillStartPeriod by remember { mutableIntStateOf(1) }
    var showEditor by remember { mutableStateOf(false) }
    var autoImportedOnce by remember { mutableStateOf(false) }

    fun importFromCalendarId(calId: Long, calName: String) {
        scope.launch {
            val count = withContext(Dispatchers.IO) {
                CalendarSyncManager.importTimetableFromCalendar(
                    context = context,
                    calendarId = calId,
                    courseDao = courseDao,
                    campusPrefs = campusPrefs,
                    replaceExisting = true,
                )
            }
            io.github.devoteeofelysia.companion.widget.EternalWidgetProvider.refreshAll(context)
            snackbar.showSnackbar(
                if (count > 0) "已从手机日历「$calName」搬来 $count 节课并校准作息时间 ♪"
                else "「$calName」里暂未找到可导入的课程日程哦～"
            )
        }
    }

    fun openCalendarImportFlow() {
        scope.launch {
            val cals = withContext(Dispatchers.IO) { CalendarSyncManager.listCalendars(context) }
            if (cals.isEmpty()) {
                snackbar.showSnackbar("未读取到手机系统日历，请确认已开启日历权限")
                return@launch
            }
            val courseCal = cals.firstOrNull { it.isCourseCalendar }
            if (courseCal != null && cals.count { it.isCourseCalendar } == 1) {
                // 直接命中专属「大学课程」日历，一步搬过来！
                importFromCalendarId(courseCal.id, courseCal.displayName)
            } else {
                systemCalendars = cals
                showCalendarPicker = true
            }
        }
    }

    val calPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants[Manifest.permission.READ_CALENDAR] == true || CalendarSyncManager.hasReadPermission(context)) {
            openCalendarImportFlow()
        } else {
            snackbar.let { host ->
                scope.launch { host.showSnackbar("未授予日历读取权限，无法搬运日历课表") }
            }
        }
    }

    // 若课表为空且已具备日历权限，自动检测手机自带「大学课程」日历一键导入一次
    LaunchedEffect(courses.isEmpty()) {
        if (courses.isEmpty() && !autoImportedOnce && CalendarSyncManager.hasReadPermission(context)) {
            autoImportedOnce = true
            val courseCal = withContext(Dispatchers.IO) {
                CalendarSyncManager.listCalendars(context).firstOrNull { it.isCourseCalendar }
            }
            if (courseCal != null) {
                importFromCalendarId(courseCal.id, courseCal.displayName)
            }
        }
    }

    val today = remember { LocalDate.now() }
    val todayDow = today.dayOfWeek.value
    val currentWeek = cfg.currentWeek(today)
    val isOddWeek = currentWeek % 2 == 1
    val nowTime = LocalTime.now()

    val todayCourses = remember(courses, todayDow, isOddWeek) {
        courses.filter { c ->
            c.dayOfWeek == todayDow && when (c.weekParity) {
                1 -> isOddWeek
                2 -> !isOddWeek
                else -> true
            }
        }.sortedBy { it.startHour * 60 + it.startMinute }
    }

    val nextCourse = remember(todayCourses, nowTime) {
        val nowMin = nowTime.hour * 60 + nowTime.minute
        todayCourses.firstOrNull { (it.endHour * 60 + it.endMinute) > nowMin }
    }

    val nextBannerText = remember(nextCourse, nowTime) {
        if (nextCourse == null) {
            "今日课程已全部结束，放松一下吧 ♪"
        } else {
            val nowMin = nowTime.hour * 60 + nowTime.minute
            val startMin = nextCourse.startHour * 60 + nextCourse.startMinute
            val diff = startMin - nowMin
            val loc = if (nextCourse.location.isNotBlank()) " @${nextCourse.location}" else ""
            when {
                diff <= 0 -> "正在上课 · ${nextCourse.name}$loc"
                diff < 60 -> "${diff}分钟后 · ${nextCourse.name}$loc"
                else -> "%02d:%02d · %s%s".format(
                    nextCourse.startHour, nextCourse.startMinute, nextCourse.name, loc
                )
            }
        }
    }

    fun rescheduleAllCourses(autoLock: Boolean) {
        scope.launch {
            withContext(Dispatchers.IO) {
                courseDao.listAll().forEach { c ->
                    CampusAlarmScheduler.scheduleCourse(context, c, cfg.preClassReminderMinutes, autoLock)
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(palette.backdropGradient))
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
                Column {
                    TimetableTopBar(
                        weekNumber = currentWeek,
                        isOdd = isOddWeek,
                        viewMode = viewMode,
                        isDark = isDark,
                        onBack = onBack,
                        onWeekClick = { showWeekPicker = true },
                        onModeChange = { viewMode = it },
                        onAddClick = {
                            editingCourse = null
                            prefillDay = todayDow
                            prefillStartPeriod = 1
                            showEditor = true
                        },
                    )
                    subTabBar?.invoke()
                }
            },
            bottomBar = {
                TimetableBottomDock(
                    isDark = isDark,
                    onImportCalendar = {
                        if (CalendarSyncManager.hasReadPermission(context)) {
                            openCalendarImportFlow()
                        } else {
                            calPermLauncher.launch(
                                arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
                            )
                        }
                    },
                    onEditBellSchedule = { showBellEditor = true },
                )
            },
        ) { inner ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(inner),
            ) {
                NextClassRibbon(
                    text = nextBannerText,
                    autoLockEnabled = cfg.classAutoStudyLock,
                    alertChipText = if (alertPolicy.meetingSilentMode) {
                        "☾ 静谧中"
                    } else {
                        AlertMode.shortBadge(alertPolicy.classAlertMode)
                    },
                    isDark = isDark,
                    onAlertChipClick = { showAlertSettings = true },
                    onToggleAutoLock = { next ->
                        campusPrefs.update { it.copy(classAutoStudyLock = next) }
                        rescheduleAllCourses(next)
                        scope.launch {
                            snackbar.showSnackbar(
                                if (next) "已开启「上课自动锁」：到点自动启动乐土自习室护航 ♪"
                                else "已关闭上课自动锁"
                            )
                        }
                    },
                )

                if (viewMode == 0) {
                    WeeklyCrystalMatrix(
                        courses = courses,
                        periods = cfg.periods,
                        today = today,
                        isOddWeek = isOddWeek,
                        nowTime = nowTime,
                        isDark = isDark,
                        onEmptySlotClick = { dow, period ->
                            editingCourse = null
                            prefillDay = dow
                            prefillStartPeriod = period
                            showEditor = true
                        },
                        onCourseClick = { course ->
                            editingCourse = course
                            showEditor = true
                        },
                    )
                } else {
                    TodayCourseTimeline(
                        courses = todayCourses,
                        isDark = isDark,
                        onCourseClick = { course ->
                            editingCourse = course
                            showEditor = true
                        },
                        onAddClick = {
                            editingCourse = null
                            prefillDay = todayDow
                            prefillStartPeriod = 1
                            showEditor = true
                        },
                    )
                }
            }
        }
    }

    if (showCalendarPicker) {
        AlertDialog(
            onDismissRequest = { showCalendarPicker = false },
            title = { Text("选择要导入的手机日历 ♪", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "挑选存放课表的日历，会自动导入课程并匹配你的上下课作息时间：",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    systemCalendars.forEach { cal ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    showCalendarPicker = false
                                    importFromCalendarId(cal.id, cal.displayName)
                                },
                            shape = RoundedCornerShape(12.dp),
                            color = if (cal.isCourseCalendar) palette.pillPinkBg else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            border = BorderStroke(1.dp, palette.cardBorder),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(cal.displayName, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    if (cal.accountName.isNotBlank()) {
                                        Text(cal.accountName, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                if (cal.isCourseCalendar) {
                                    Text("推荐", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = palette.pillPinkFg)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCalendarPicker = false }) { Text("取消") }
            },
        )
    }

    if (showAlertSettings) {
        AlertDialog(
            onDismissRequest = { showAlertSettings = false },
            title = { Text("课前提醒方式设置 ♪", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("☾ 会议 / 上课静谧模式", fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                            Text(
                                "开启后全软件所有提醒强制静默，绝不响铃",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = alertPolicy.meetingSilentMode,
                            onCheckedChange = { v ->
                                app.container.alertPolicy.update { it.copy(meetingSilentMode = v) }
                            },
                        )
                    }
                    Text("课前提醒方式", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            AlertMode.OFF to "关闭",
                            AlertMode.SILENT to "静默",
                            AlertMode.VIBRATE to "震动",
                            AlertMode.RING to "响铃",
                        ).forEach { (mode, lb) ->
                            val selected = alertPolicy.classAlertMode == mode
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        app.container.alertPolicy.update { it.copy(classAlertMode = mode) }
                                    },
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) Color(0xFFEB72A8) else palette.pillPurpleBg,
                            ) {
                                Text(
                                    text = lb,
                                    modifier = Modifier.padding(vertical = 8.dp),
                                    textAlign = TextAlign.Center,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) Color.White else palette.pillPurpleFg,
                                )
                            }
                        }
                    }
                    Text("提前提醒时间", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(5, 10, 15, 20).forEach { mins ->
                            val selected = cfg.preClassReminderMinutes == mins
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        campusPrefs.update { it.copy(preClassReminderMinutes = mins) }
                                        rescheduleAllCourses(cfg.classAutoStudyLock)
                                    },
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) Color(0xFF9C6DE4) else palette.pillPinkBg,
                            ) {
                                Text(
                                    text = "${mins}分钟",
                                    modifier = Modifier.padding(vertical = 7.dp),
                                    textAlign = TextAlign.Center,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) Color.White else palette.pillPinkFg,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAlertSettings = false }) { Text("完成 ♪") }
            },
        )
    }

    if (showBellEditor) {
        BellScheduleEditorDialog(
            currentPeriods = cfg.periods,
            onDismiss = { showBellEditor = false },
            onSave = { updatedPeriods ->
                campusPrefs.setPeriods(updatedPeriods)
                showBellEditor = false
                scope.launch {
                    // 同步更新已有课程对应节次的起止时间，并重排课前提醒
                    withContext(Dispatchers.IO) {
                        courseDao.listAll().forEach { c ->
                            val (s, e) = CampusPrefs.periodRangeTimes(c.startPeriod, c.endPeriod, updatedPeriods)
                            val refreshed = c.copy(
                                startHour = s.startHour,
                                startMinute = s.startMinute,
                                endHour = e.endHour,
                                endMinute = e.endMinute,
                            )
                            courseDao.update(refreshed)
                            CampusAlarmScheduler.scheduleCourse(
                                context, refreshed, cfg.preClassReminderMinutes, cfg.classAutoStudyLock
                            )
                        }
                    }
                    io.github.devoteeofelysia.companion.widget.EternalWidgetProvider.refreshAll(context)
                    snackbar.showSnackbar("作息时间已更新，课表与课前提醒已自动同步 ♪")
                }
            },
        )
    }

    if (showEditor) {
        CourseEditorDialog(
            initial = editingCourse,
            periods = cfg.periods,
            defaultDay = prefillDay,
            defaultStartPeriod = prefillStartPeriod,
            onDismiss = { showEditor = false },
            onDelete = editingCourse?.let { target ->
                {
                    showEditor = false
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            CampusAlarmScheduler.cancelCourse(context, target.id)
                            courseDao.deleteById(target.id)
                        }
                        io.github.devoteeofelysia.companion.widget.EternalWidgetProvider.refreshAll(context)
                        snackbar.showSnackbar("已删除课程《${target.name}》")
                    }
                }
            },
            onSave = { entity, syncLeftRail ->
                showEditor = false
                if (syncLeftRail) {
                    campusPrefs.syncPeriodsFromCourse(
                        startPeriod = entity.startPeriod,
                        endPeriod = entity.endPeriod,
                        startHour = entity.startHour,
                        startMinute = entity.startMinute,
                        endHour = entity.endHour,
                        endMinute = entity.endMinute,
                    )
                }
                scope.launch {
                    withContext(Dispatchers.IO) {
                        val id = if (entity.id == 0L) courseDao.insert(entity) else {
                            courseDao.update(entity)
                            entity.id
                        }
                        val saved = courseDao.byId(id) ?: entity.copy(id = id)
                        CampusAlarmScheduler.scheduleCourse(
                            context,
                            saved,
                            cfg.preClassReminderMinutes,
                            cfg.classAutoStudyLock,
                        )
                    }
                    io.github.devoteeofelysia.companion.widget.EternalWidgetProvider.refreshAll(context)
                    val alertHint = AlertMode.label(alertPolicy.effectiveMode(alertPolicy.classAlertMode))
                    snackbar.showSnackbar("已保存《${entity.name}》（左侧时间栏已同步 · 课前提醒：$alertHint）♪")
                }
            },
        )
    }

    if (showWeekPicker) {
        var weekInput by remember { mutableIntStateOf(currentWeek) }
        AlertDialog(
            onDismissRequest = { showWeekPicker = false },
            title = { Text("调整当前教学周 ♪", fontWeight = FontWeight.Bold) },
            text = {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        modifier = Modifier.size(40.dp).clip(CircleShape).clickable {
                            weekInput = (weekInput - 1).coerceAtLeast(1)
                        },
                        shape = CircleShape,
                        color = palette.pillPinkBg,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("−", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = palette.pillPinkFg)
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "第 $weekInput 周",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (weekInput % 2 == 1) "当前为单周" else "当前为双周",
                            fontSize = 12.sp,
                            color = palette.subtitleColor,
                        )
                    }
                    Surface(
                        modifier = Modifier.size(40.dp).clip(CircleShape).clickable {
                            weekInput = (weekInput + 1).coerceAtMost(25)
                        },
                        shape = CircleShape,
                        color = palette.pillPinkBg,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("+", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = palette.pillPinkFg)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    campusPrefs.setCurrentWeek(weekInput)
                    showWeekPicker = false
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showWeekPicker = false }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun TimetableTopBar(
    weekNumber: Int,
    isOdd: Boolean,
    viewMode: Int,
    isDark: Boolean,
    onBack: () -> Unit,
    onWeekClick: () -> Unit,
    onModeChange: (Int) -> Unit,
    onAddClick: () -> Unit,
) {
    val palette = LocalElysiaPalette.current
    val today = remember { LocalDate.now() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(34.dp).clip(CircleShape).clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Text("←", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = palette.iconChipTint)
            }
            Spacer(Modifier.width(4.dp))
            Column(modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onWeekClick).padding(horizontal = 4.dp)) {
                Text(
                    text = "时光课表 · 第 $weekNumber 周 ▾",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "${today.year}年${today.monthValue}月 · ${if (isOdd) "单周" else "双周"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.subtitleColor,
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (isDark) Color(0xFF2B2040) else Color(0x88ECD6E8),
            ) {
                Row(modifier = Modifier.padding(2.dp)) {
                    SegmentTab("周格", viewMode == 0, isDark) { onModeChange(0) }
                    SegmentTab("今日", viewMode == 1, isDark) { onModeChange(1) }
                }
            }

            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(Color(0xFFEB72A8), Color(0xFFB57AE6))))
                    .clickable(onClick = onAddClick),
                contentAlignment = Alignment.Center,
            ) {
                Text("+", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SegmentTab(label: String, selected: Boolean, isDark: Boolean, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable(onClick = onClick),
        shape = RoundedCornerShape(999.dp),
        color = when {
            selected && isDark -> Color(0xFF473060)
            selected -> Color.White
            else -> Color.Transparent
        },
        shadowElevation = if (selected) 2.dp else 0.dp,
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 4.dp),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            color = when {
                selected && isDark -> Color(0xFFFFCFE4)
                selected -> Color(0xFFB43B74)
                isDark -> Color(0xFFC5AECB)
                else -> Color(0xFF7C5886)
            },
        )
    }
}

@Composable
private fun NextClassRibbon(
    text: String,
    autoLockEnabled: Boolean,
    alertChipText: String,
    isDark: Boolean,
    onAlertChipClick: () -> Unit,
    onToggleAutoLock: (Boolean) -> Unit,
) {
    val bgBrush = if (isDark) {
        Brush.linearGradient(listOf(Color(0xFF332044), Color(0xFF271E3E)))
    } else {
        Brush.linearGradient(listOf(Color(0xFFFEEAF4), Color(0xFFEEE5FF)))
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bgBrush)
            .border(1.dp, Color(0x45E276A8), RoundedCornerShape(14.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.weight(1f).padding(end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Color(0xFFE95484)))
            Text(
                text = text,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onAlertChipClick),
                shape = RoundedCornerShape(999.dp),
                color = if (isDark) Color(0xFF1F1630) else Color.White,
                border = BorderStroke(1.dp, Color(0x45E276A8)),
            ) {
                Text(
                    text = alertChipText,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isDark) Color(0xFFFFCFE4) else Color(0xFFA6346C),
                )
            }

            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable { onToggleAutoLock(!autoLockEnabled) },
                shape = RoundedCornerShape(999.dp),
                color = if (isDark) Color(0xFF1F1630) else Color.White,
                border = BorderStroke(1.dp, if (autoLockEnabled) Color(0x66B578E0) else Color(0x33B09BB8)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "上课锁",
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (autoLockEnabled) {
                            if (isDark) Color(0xFFE5C4FF) else Color(0xFF7C3D99)
                        } else Color(0xFF9C84A6),
                    )
                    Box(
                        modifier = Modifier
                            .size(width = 20.dp, height = 11.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(
                                if (autoLockEnabled) Brush.horizontalGradient(listOf(Color(0xFFEA73A9), Color(0xFFB47AE6)))
                                else Brush.horizontalGradient(listOf(Color(0xFF8B7B96), Color(0xFF8B7B96)))
                            )
                            .padding(1.5.dp),
                        contentAlignment = if (autoLockEnabled) Alignment.CenterEnd else Alignment.CenterStart,
                    ) {
                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Color.White))
                    }
                }
            }
        }
    }
}

@Composable
private fun TimetableBottomDock(
    isDark: Boolean,
    onImportCalendar: () -> Unit,
    onEditBellSchedule: () -> Unit,
) {
    val palette = LocalElysiaPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Surface(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(14.dp))
                .clickable(onClick = onImportCalendar),
            shape = RoundedCornerShape(14.dp),
            color = palette.cardBg,
            border = BorderStroke(1.dp, palette.cardBorder),
        ) {
            Text(
                text = "📅 导入日历课表",
                modifier = Modifier.padding(vertical = 10.dp).fillMaxWidth(),
                textAlign = TextAlign.Center,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = if (isDark) palette.pillPinkFg else Color(0xFF6B3B73),
            )
        }
        Surface(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(14.dp))
                .clickable(onClick = onEditBellSchedule),
            shape = RoundedCornerShape(14.dp),
            color = palette.cardBg,
            border = BorderStroke(1.dp, palette.cardBorder),
        ) {
            Text(
                text = "⏰ 自定义作息时间",
                modifier = Modifier.padding(vertical = 10.dp).fillMaxWidth(),
                textAlign = TextAlign.Center,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = if (isDark) palette.pillPurpleFg else Color(0xFF6B3B73),
            )
        }
    }
}

@Composable
private fun WeeklyCrystalMatrix(
    courses: List<CourseEntity>,
    periods: List<PeriodTime>,
    today: LocalDate,
    isOddWeek: Boolean,
    nowTime: LocalTime,
    isDark: Boolean,
    onEmptySlotClick: (dayOfWeek: Int, period: Int) -> Unit,
    onCourseClick: (CourseEntity) -> Unit,
) {
    val monday = remember(today) { today.with(DayOfWeek.MONDAY) }
    val dayDates = remember(monday) { (0..6).map { monday.plusDays(it.toLong()) } }
    val dayNames = listOf("一", "二", "三", "四", "五", "六", "日")
    val todayDow = today.dayOfWeek.value
    val activePeriods = periods.ifEmpty { CampusPrefs.PRESET_0830 }
    val rowHeight: Dp = 56.dp
    val totalHeight: Dp = rowHeight * activePeriods.size

    val firstStartMin = activePeriods.first().startMinutes()
    val lastEndMin = activePeriods.last().endMinutes().coerceAtLeast(firstStartMin + 60)
    val nowLineRatio: Float? = remember(nowTime, firstStartMin, lastEndMin) {
        val m = nowTime.hour * 60 + nowTime.minute
        if (m in (firstStartMin - 20)..(lastEndMin + 20)) {
            ((m - firstStartMin).toFloat() / (lastEndMin - firstStartMin).toFloat()).coerceIn(0.01f, 0.99f)
        } else null
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp)) {
        // 星期表头
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.width(36.dp), contentAlignment = Alignment.Center) {
                Text(
                    text = "${today.monthValue}月",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            dayDates.forEachIndexed { idx, d ->
                val isTodayCol = (idx + 1) == todayDow
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 1.5.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .then(
                            if (isTodayCol) Modifier.background(
                                Brush.linearGradient(listOf(Color(0xFFEC70A8), Color(0xFFB57CE6)))
                            ) else Modifier
                        )
                        .padding(vertical = 3.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = dayNames[idx],
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isTodayCol) Color.White else MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = d.dayOfMonth.toString(),
                        fontSize = 9.sp,
                        color = if (isTodayCol) Color.White.copy(alpha = 0.88f) else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // 可滚动 7×10 水晶矩阵主体
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        ) {
            Box(modifier = Modifier.fillMaxWidth().height(totalHeight)) {
                Row(modifier = Modifier.fillMaxSize()) {
                    // 左侧节次标尺列（实时展示自定义起止作息）
                    Column(modifier = Modifier.width(36.dp).fillMaxHeight()) {
                        activePeriods.forEach { p ->
                            Box(
                                modifier = Modifier.fillMaxWidth().height(rowHeight),
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = p.period.toString(),
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.82f),
                                    )
                                    Text(
                                        text = p.startLabel(),
                                        fontSize = 8.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = p.endLabel(),
                                        fontSize = 7.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                    )
                                }
                            }
                        }
                    }

                    // 7 天列
                    for (dow in 1..7) {
                        val dayCourses = courses.filter { it.dayOfWeek == dow }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .background(
                                    if (dow == todayDow) {
                                        if (isDark) Color(0x18F2A6CC) else Color(0x14F2A6CC)
                                    } else Color.Transparent
                                ),
                        ) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                for (p in 1..10) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(rowHeight)
                                            .clickable { onEmptySlotClick(dow, p) }
                                    ) {
                                        Canvas(modifier = Modifier.fillMaxSize()) {
                                            drawLine(
                                                color = if (isDark) Color(0x22E8B4DA) else Color(0x28CBA8C6),
                                                start = Offset(0f, size.height),
                                                end = Offset(size.width, size.height),
                                                strokeWidth = 0.8.dp.toPx(),
                                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)),
                                            )
                                        }
                                    }
                                }
                            }

                            dayCourses.forEach { c ->
                                val s = c.startPeriod.coerceIn(1, 10)
                                val e = c.endPeriod.coerceIn(s, 10)
                                val topOffset = rowHeight * (s - 1) + 2.dp
                                val blockHeight = rowHeight * (e - s + 1) - 4.dp
                                val pal = COURSE_PALETTES[c.colorIndex.coerceIn(0, COURSE_PALETTES.lastIndex)]
                                val bgTop = if (isDark) pal.darkBgTop else pal.bgTop
                                val bgBot = if (isDark) pal.darkBgBottom else pal.bgBottom
                                val fg = if (isDark) pal.darkFg else pal.fg

                                val activeThisWeek = when (c.weekParity) {
                                    1 -> isOddWeek
                                    2 -> !isOddWeek
                                    else -> true
                                }
                                val nowMin = nowTime.hour * 60 + nowTime.minute
                                val isNowOrSoon = dow == todayDow && activeThisWeek &&
                                    nowMin in (c.startHour * 60 + c.startMinute - 30)..(c.endHour * 60 + c.endMinute)

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 2.dp)
                                        .offset(y = topOffset)
                                        .height(blockHeight)
                                        .alpha(if (activeThisWeek) 1f else 0.42f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Brush.verticalGradient(listOf(bgTop, bgBot)))
                                        .then(
                                            if (isNowOrSoon) Modifier.border(
                                                1.8.dp, Color(0xFFE85284), RoundedCornerShape(10.dp)
                                            ) else Modifier
                                        )
                                        .clickable { onCourseClick(c) },
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(3.dp)
                                            .fillMaxHeight()
                                            .background(pal.accent)
                                    )
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(start = 5.dp, end = 3.dp, top = 4.dp, bottom = 4.dp),
                                        verticalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = c.name,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = fg,
                                            lineHeight = 12.sp,
                                            maxLines = if (e - s >= 1) 4 else 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        val sub = buildString {
                                            if (c.location.isNotBlank()) append("@${c.location}")
                                            if (!activeThisWeek) {
                                                if (isNotEmpty()) append(" ")
                                                append(if (c.weekParity == 1) "[单]" else "[双]")
                                            }
                                        }
                                        if (sub.isNotBlank()) {
                                            Text(
                                                text = sub,
                                                fontSize = 8.5.sp,
                                                color = fg.copy(alpha = 0.85f),
                                                lineHeight = 10.sp,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (nowLineRatio != null) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val y = size.height * nowLineRatio
                        val leftX = 36.dp.toPx()
                        drawLine(
                            brush = Brush.horizontalGradient(
                                listOf(Color(0x44EB4C80), Color(0xFFEB4C80), Color(0x44EB4C80))
                            ),
                            start = Offset(leftX, y),
                            end = Offset(size.width - 4.dp.toPx(), y),
                            strokeWidth = 1.6.dp.toPx(),
                        )
                        val colW = (size.width - leftX) / 7f
                        val dotX = leftX + colW * (todayDow - 0.5f)
                        drawCircle(color = Color(0xFFEB4C80), radius = 4.dp.toPx(), center = Offset(dotX, y))
                    }
                }
            }
        }
    }
}

@Composable
private fun TodayCourseTimeline(
    courses: List<CourseEntity>,
    isDark: Boolean,
    onCourseClick: (CourseEntity) -> Unit,
    onAddClick: () -> Unit,
) {
    if (courses.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("今天没有排课哦，自由支配的一天 ♪", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
                TextButton(onClick = onAddClick) { Text("+ 添加一门课") }
            }
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(courses, key = { it.id }) { c ->
            val pal = COURSE_PALETTES[c.colorIndex.coerceIn(0, COURSE_PALETTES.lastIndex)]
            val bg = if (isDark) pal.darkBgTop else pal.bgTop.copy(alpha = 0.78f)
            val fg = if (isDark) pal.darkFg else pal.fg
            Surface(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable { onCourseClick(c) },
                shape = RoundedCornerShape(18.dp),
                color = bg,
                border = BorderStroke(1.dp, pal.accent.copy(alpha = 0.42f)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(horizontalAlignment = Alignment.End, modifier = Modifier.width(54.dp)) {
                        Text(
                            "%02d:%02d".format(c.startHour, c.startMinute),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = fg,
                        )
                        Text(
                            "%02d:%02d".format(c.endHour, c.endMinute),
                            fontSize = 11.sp,
                            color = fg.copy(alpha = 0.74f),
                        )
                    }
                    Box(modifier = Modifier.width(3.dp).height(38.dp).clip(RoundedCornerShape(99.dp)).background(pal.accent))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(c.name, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = fg)
                        val loc = c.location.ifBlank { "未填写教室" }
                        Text("第 ${c.startPeriod}–${c.endPeriod} 节 · $loc", fontSize = 12.sp, color = fg.copy(alpha = 0.82f))
                    }
                }
            }
        }
    }
}

/** 自定义 10 节上下课作息时间弹层（内置 08:30 / 08:00 一键预设 + 逐节可编辑）。 */
@Composable
private fun BellScheduleEditorDialog(
    currentPeriods: List<PeriodTime>,
    onDismiss: () -> Unit,
    onSave: (List<PeriodTime>) -> Unit,
) {
    val palette = LocalElysiaPalette.current
    val startTexts = remember(currentPeriods) {
        mutableStateListOf<String>().apply {
            currentPeriods.forEach { add(it.startLabel()) }
        }
    }
    val endTexts = remember(currentPeriods) {
        mutableStateListOf<String>().apply {
            currentPeriods.forEach { add(it.endLabel()) }
        }
    }
    var err by remember { mutableStateOf<String?>(null) }

    fun applyPreset(preset: List<PeriodTime>) {
        preset.forEachIndexed { idx, p ->
            if (idx < startTexts.size) startTexts[idx] = p.startLabel()
            if (idx < endTexts.size) endTexts[idx] = p.endLabel()
        }
        err = null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("自定义作息时间 ♪", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "可一键套用常见作息，或手动修改每一节的起止时间（格式 HH:mm）：",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable {
                            applyPreset(CampusPrefs.PRESET_0830)
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = palette.pillPinkBg,
                    ) {
                        Text(
                            "08:30 开课\n12:10 下课",
                            modifier = Modifier.padding(vertical = 6.dp).fillMaxWidth(),
                            textAlign = TextAlign.Center,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.pillPinkFg,
                        )
                    }
                    Surface(
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable {
                            applyPreset(CampusPrefs.PRESET_0800)
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = palette.pillPurpleBg,
                    ) {
                        Text(
                            "08:00 开课\n11:50 下课",
                            modifier = Modifier.padding(vertical = 6.dp).fillMaxWidth(),
                            textAlign = TextAlign.Center,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.pillPurpleFg,
                        )
                    }
                }

                for (i in 0 until 10) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "第${i + 1}节",
                            modifier = Modifier.width(42.dp),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        OutlinedTextField(
                            value = startTexts[i],
                            onValueChange = { startTexts[i] = it; err = null },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            textStyle = MaterialTheme.typography.bodySmall,
                        )
                        Text("–", fontWeight = FontWeight.Bold)
                        OutlinedTextField(
                            value = endTexts[i],
                            onValueChange = { endTexts[i] = it; err = null },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            textStyle = MaterialTheme.typography.bodySmall,
                        )
                    }
                }

                err?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val parsed = ArrayList<PeriodTime>(10)
                for (i in 0 until 10) {
                    val s = CampusPrefs.parseHm(startTexts[i])
                    val e = CampusPrefs.parseHm(endTexts[i])
                    if (s == null || e == null) {
                        err = "第 ${i + 1} 节时间格式不对，请用 HH:mm（如 08:30）"
                        return@TextButton
                    }
                    parsed += PeriodTime(i + 1, s.first, s.second, e.first, e.second)
                }
                onSave(parsed)
            }) { Text("保存作息 ♪") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

@Composable
private fun CourseEditorDialog(
    initial: CourseEntity?,
    periods: List<PeriodTime>,
    defaultDay: Int,
    defaultStartPeriod: Int,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)?,
    onSave: (CourseEntity, syncLeftRail: Boolean) -> Unit,
) {
    val initStartP = initial?.startPeriod ?: defaultStartPeriod.coerceIn(1, 9)
    val initEndP = initial?.endPeriod ?: (defaultStartPeriod + 1).coerceIn(1, 10)
    val (defStart, defEnd) = CampusPrefs.periodRangeTimes(initStartP, initEndP, periods)

    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var location by remember { mutableStateOf(initial?.location.orEmpty()) }
    var dow by remember { mutableIntStateOf(initial?.dayOfWeek ?: defaultDay.coerceIn(1, 7)) }
    var startP by remember { mutableIntStateOf(initStartP) }
    var endP by remember { mutableIntStateOf(initEndP) }
    var startTimeText by remember {
        mutableStateOf(
            if (initial != null) "%02d:%02d".format(initial.startHour, initial.startMinute)
            else defStart.startLabel()
        )
    }
    var endTimeText by remember {
        mutableStateOf(
            if (initial != null) "%02d:%02d".format(initial.endHour, initial.endMinute)
            else defEnd.endLabel()
        )
    }
    var syncLeftRail by remember { mutableStateOf(true) }
    var parity by remember { mutableIntStateOf(initial?.weekParity ?: 0) }
    var colorIdx by remember { mutableIntStateOf(initial?.colorIndex ?: (dow % COURSE_PALETTES.size)) }
    var err by remember { mutableStateOf<String?>(null) }

    fun syncClockFromPeriods(sp: Int, ep: Int) {
        val (s, e) = CampusPrefs.periodRangeTimes(sp, ep, periods)
        startTimeText = s.startLabel()
        endTimeText = e.endLabel()
    }

    val dayLabels = listOf("一", "二", "三", "四", "五", "六", "日")
    val parityLabels = listOf("每周", "单周", "双周")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "添加课程 ♪" else "编辑课程 ♪", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; err = null },
                    label = { Text("课程名称（如：微积分）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = { Text("上课教室（如：教西D303）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Text("星期", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    dayLabels.forEachIndexed { idx, lb ->
                        val d = idx + 1
                        Surface(
                            modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable { dow = d },
                            shape = RoundedCornerShape(10.dp),
                            color = if (dow == d) Color(0xFFEB72A8) else Color(0x22B57AE6),
                        ) {
                            Text(
                                text = lb,
                                modifier = Modifier.padding(vertical = 6.dp),
                                textAlign = TextAlign.Center,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (dow == d) Color.White else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(text = "第 $startP–$endP 节", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = {
                            val len = (endP - startP).coerceAtLeast(0)
                            startP = (startP - 1).coerceAtLeast(1)
                            endP = (startP + len).coerceAtMost(10)
                            syncClockFromPeriods(startP, endP)
                        }) { Text("早1节") }
                        TextButton(onClick = {
                            val len = (endP - startP).coerceAtLeast(0)
                            startP = (startP + 1).coerceAtMost(10)
                            endP = (startP + len).coerceAtMost(10)
                            syncClockFromPeriods(startP, endP)
                        }) { Text("晚1节") }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1 to "1节", 2 to "2节连堂", 3 to "3节大课").forEach { (len, lb) ->
                        val selected = (endP - startP + 1) == len
                        Surface(
                            modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable {
                                endP = (startP + len - 1).coerceAtMost(10)
                                syncClockFromPeriods(startP, endP)
                            },
                            shape = RoundedCornerShape(999.dp),
                            color = if (selected) Color(0xFFEB72A8) else Color(0x20EB76AA),
                        ) {
                            Text(
                                lb,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) Color.White else MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }

                // 可自由微调的上下课精确时钟
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = startTimeText,
                        onValueChange = { startTimeText = it; err = null },
                        label = { Text("上课时间") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = endTimeText,
                        onValueChange = { endTimeText = it; err = null },
                        label = { Text("下课时间") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("同步更新左侧时间栏（第 $startP–$endP 节）", fontSize = 11.5.sp)
                    Switch(checked = syncLeftRail, onCheckedChange = { syncLeftRail = it })
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    parityLabels.forEachIndexed { i, lb ->
                        Surface(
                            modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable { parity = i },
                            shape = RoundedCornerShape(999.dp),
                            color = if (parity == i) Color(0xFF9C6DE4) else Color(0x209C6DE4),
                        ) {
                            Text(
                                lb,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (parity == i) Color.White else MaterialTheme.colorScheme.secondary,
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("晶格颜色", fontSize = 12.sp)
                    COURSE_PALETTES.forEachIndexed { idx, p ->
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(p.accent)
                                .then(
                                    if (colorIdx == idx) Modifier.border(2.5.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                    else Modifier
                                )
                                .clickable { colorIdx = idx }
                        )
                    }
                }

                err?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val n = name.trim()
                if (n.isBlank()) {
                    err = "请填写课程名称♪"
                    return@TextButton
                }
                val s = CampusPrefs.parseHm(startTimeText)
                val e = CampusPrefs.parseHm(endTimeText)
                if (s == null || e == null) {
                    err = "上下课时间请填 HH:mm（如 08:30）"
                    return@TextButton
                }
                val entity = (initial ?: CourseEntity(
                    name = n,
                    dayOfWeek = dow,
                    startPeriod = startP,
                    endPeriod = endP,
                    startHour = s.first,
                    startMinute = s.second,
                    endHour = e.first,
                    endMinute = e.second,
                )).copy(
                    name = n,
                    location = location.trim(),
                    dayOfWeek = dow,
                    startPeriod = startP,
                    endPeriod = endP,
                    startHour = s.first,
                    startMinute = s.second,
                    endHour = e.first,
                    endMinute = e.second,
                    weekParity = parity,
                    colorIndex = colorIdx,
                )
                onSave(entity, syncLeftRail)
            }) { Text("保存 ♪") }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text("删除", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        },
    )
}
