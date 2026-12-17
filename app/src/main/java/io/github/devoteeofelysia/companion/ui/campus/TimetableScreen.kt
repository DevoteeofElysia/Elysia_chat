package io.github.devoteeofelysia.companion.ui.campus

import androidx.activity.compose.BackHandler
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import io.github.devoteeofelysia.companion.campus.CampusAlarmScheduler
import io.github.devoteeofelysia.companion.campus.CampusPrefs
import io.github.devoteeofelysia.companion.data.db.CourseEntity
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
    val label: String,
)

private val COURSE_PALETTES = listOf(
    CoursePalette(Color(0xFFFFE1EE), Color(0xFFFBD0E6), Color(0xFF8A2155), Color(0xFFE85E98), "樱粉"),
    CoursePalette(Color(0xFFEDE4FF), Color(0xFFDFCEFF), Color(0xFF542B8A), Color(0xFF9666E2), "薰衣草"),
    CoursePalette(Color(0xFFE0F2FF), Color(0xFFCCE7FF), Color(0xFF1E5485), Color(0xFF4CA0E8), "晴空蓝"),
    CoursePalette(Color(0xFFDDF7EE), Color(0xFFC8F0E3), Color(0xFF17624C), Color(0xFF38B48B), "薄荷青"),
    CoursePalette(Color(0xFFFFECD9), Color(0xFFFFDEC2), Color(0xFF8C4716), Color(0xFFEB8D46), "蜜桃橘"),
)

/**
 * 晶格周课表（v1.6.0 差异化重设计）：
 * - 真实大学生 7×10 水晶矩阵网格课表（类似 WakeUp 视觉直觉），与 DDL 时间轴完全区分；
 * - 顶部紧凑「下一节提示 + 上课自动锁开关」条；
 * - 实时当前时间玫瑰红线、点击空白格直接加课、点击课程卡编辑/删除、支持周格/今日视图切换。
 */
@Composable
fun TimetableScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val app = context.applicationContext as CompanionApp
    val courseDao = app.container.db.courseDao()
    val campusPrefs = app.container.campusPrefs
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    val courses by courseDao.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    val cfg by campusPrefs.config.collectAsStateWithLifecycle()

    var viewMode by remember { mutableIntStateOf(0) } // 0=周格, 1=今日
    var showWeekPicker by remember { mutableStateOf(false) }
    var editingCourse by remember { mutableStateOf<CourseEntity?>(null) }
    var prefillDay by remember { mutableIntStateOf(LocalDate.now().dayOfWeek.value) }
    var prefillStartPeriod by remember { mutableIntStateOf(1) }
    var showEditor by remember { mutableStateOf(false) }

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
        }.sortedBy { it.startPeriod }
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
            .background(Brush.verticalGradient(listOf(Color(0xFFFFFBFD), Color(0xFFFAF3FA))))
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
                TimetableTopBar(
                    weekNumber = currentWeek,
                    isOdd = isOddWeek,
                    viewMode = viewMode,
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
            },
        ) { inner ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(inner)
                    .navigationBarsPadding(),
            ) {
                // 顶部紧凑「下一节 + 上课锁」条
                NextClassRibbon(
                    text = nextBannerText,
                    autoLockEnabled = cfg.classAutoStudyLock,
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
                        today = today,
                        isOddWeek = isOddWeek,
                        nowTime = nowTime,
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

    if (showEditor) {
        CourseEditorDialog(
            initial = editingCourse,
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
                        snackbar.showSnackbar("已删除课程《${target.name}》")
                    }
                }
            },
            onSave = { entity ->
                showEditor = false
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
                    snackbar.showSnackbar("已保存《${entity.name}》，课前 ${cfg.preClassReminderMinutes} 分钟后台精准提醒 ♪")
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
                        color = Color(0x22EB76AA),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("−", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color(0xFF9C3068))
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "第 $weekInput 周",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF321B3A),
                        )
                        Text(
                            text = if (weekInput % 2 == 1) "当前为单周" else "当前为双周",
                            fontSize = 12.sp,
                            color = Color(0xFF846090),
                        )
                    }
                    Surface(
                        modifier = Modifier.size(40.dp).clip(CircleShape).clickable {
                            weekInput = (weekInput + 1).coerceAtMost(25)
                        },
                        shape = CircleShape,
                        color = Color(0x22EB76AA),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("+", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color(0xFF9C3068))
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
    onBack: () -> Unit,
    onWeekClick: () -> Unit,
    onModeChange: (Int) -> Unit,
    onAddClick: () -> Unit,
) {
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
                Text("←", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color(0xFF6E3F7A))
            }
            Spacer(Modifier.width(4.dp))
            Column(modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onWeekClick).padding(horizontal = 4.dp)) {
                Text(
                    text = "时光课表 · 第 $weekNumber 周 ▾",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF2D1835),
                )
                Text(
                    text = "${today.year}年${today.monthValue}月 · ${if (isOdd) "单周" else "双周"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF846090),
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // 分段切换：周格 | 今日
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color(0x88ECD6E8),
            ) {
                Row(modifier = Modifier.padding(2.dp)) {
                    SegmentTab("周格", viewMode == 0) { onModeChange(0) }
                    SegmentTab("今日", viewMode == 1) { onModeChange(1) }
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
private fun SegmentTab(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable(onClick = onClick),
        shape = RoundedCornerShape(999.dp),
        color = if (selected) Color.White else Color.Transparent,
        shadowElevation = if (selected) 2.dp else 0.dp,
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 4.dp),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            color = if (selected) Color(0xFFB43B74) else Color(0xFF7C5886),
        )
    }
}

@Composable
private fun NextClassRibbon(
    text: String,
    autoLockEnabled: Boolean,
    onToggleAutoLock: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Brush.linearGradient(listOf(Color(0xFFFEEAF4), Color(0xFFEEE5FF))))
            .border(1.dp, Color(0x45E276A8), RoundedCornerShape(14.dp))
            .padding(horizontal = 11.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.weight(1f).padding(end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFE95484))
            )
            Text(
                text = text,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF3D1F45),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Surface(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .clickable { onToggleAutoLock(!autoLockEnabled) },
            shape = RoundedCornerShape(999.dp),
            color = Color.White,
            border = BorderStroke(1.dp, if (autoLockEnabled) Color(0x66B578E0) else Color(0x33B09BB8)),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = "上课锁",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (autoLockEnabled) Color(0xFF7C3D99) else Color(0xFF8B7394),
                )
                Box(
                    modifier = Modifier
                        .size(width = 22.dp, height = 12.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(
                            if (autoLockEnabled) Brush.horizontalGradient(listOf(Color(0xFFEA73A9), Color(0xFFB47AE6)))
                            else Brush.horizontalGradient(listOf(Color(0xFFD5C7DB), Color(0xFFD5C7DB)))
                        )
                        .padding(1.5.dp),
                    contentAlignment = if (autoLockEnabled) Alignment.CenterEnd else Alignment.CenterStart,
                ) {
                    Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(Color.White))
                }
            }
        }
    }
}

@Composable
private fun WeeklyCrystalMatrix(
    courses: List<CourseEntity>,
    today: LocalDate,
    isOddWeek: Boolean,
    nowTime: LocalTime,
    onEmptySlotClick: (dayOfWeek: Int, period: Int) -> Unit,
    onCourseClick: (CourseEntity) -> Unit,
) {
    val monday = remember(today) { today.with(DayOfWeek.MONDAY) }
    val dayDates = remember(monday) { (0..6).map { monday.plusDays(it.toLong()) } }
    val dayNames = listOf("一", "二", "三", "四", "五", "六", "日")
    val todayDow = today.dayOfWeek.value
    val periods = CampusPrefs.DEFAULT_PERIODS
    val rowHeight: Dp = 56.dp
    val totalHeight: Dp = rowHeight * periods.size

    // 计算当前时间线在 08:00~20:40 网格中的比例
    val nowLineRatio: Float? = remember(nowTime) {
        val m = nowTime.hour * 60 + nowTime.minute
        if (m in 460..1260) {
            ((m - 480).toFloat() / (1240 - 480).toFloat()).coerceIn(0.01f, 0.99f)
        } else null
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp)) {
        // 星期表头
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.width(34.dp), contentAlignment = Alignment.Center) {
                Text(
                    text = "${today.monthValue}月",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF9B7BA6),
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
                        color = if (isTodayCol) Color.White else Color(0xFF442A4C),
                    )
                    Text(
                        text = d.dayOfMonth.toString(),
                        fontSize = 9.sp,
                        color = if (isTodayCol) Color.White.copy(alpha = 0.88f) else Color(0xFF8F7498),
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
                // 底层虚线节次网格 + 今日列淡粉底
                Row(modifier = Modifier.fillMaxSize()) {
                    // 左侧节次标尺列
                    Column(modifier = Modifier.width(34.dp).fillMaxHeight()) {
                        periods.forEach { p ->
                            Box(
                                modifier = Modifier.fillMaxWidth().height(rowHeight),
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = p.period.toString(),
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFF6E5078),
                                    )
                                    Text(
                                        text = p.startLabel(),
                                        fontSize = 8.sp,
                                        color = Color(0xFFA287AA),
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
                                .background(if (dow == todayDow) Color(0x14F2A6CC) else Color.Transparent),
                        ) {
                            // 可点击空白格（点击空白格快速加课）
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
                                                color = Color(0x28CBA8C6),
                                                start = Offset(0f, size.height),
                                                end = Offset(size.width, size.height),
                                                strokeWidth = 0.8.dp.toPx(),
                                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)),
                                            )
                                        }
                                    }
                                }
                            }

                            // 叠加彩色半透明课程水晶块
                            dayCourses.forEach { c ->
                                val s = c.startPeriod.coerceIn(1, 10)
                                val e = c.endPeriod.coerceIn(s, 10)
                                val topOffset = rowHeight * (s - 1) + 2.dp
                                val blockHeight = rowHeight * (e - s + 1) - 4.dp
                                val pal = COURSE_PALETTES[c.colorIndex.coerceIn(0, COURSE_PALETTES.lastIndex)]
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
                                        .background(Brush.verticalGradient(listOf(pal.bgTop, pal.bgBottom)))
                                        .then(
                                            if (isNowOrSoon) Modifier.border(
                                                1.8.dp, Color(0xFFE85284), RoundedCornerShape(10.dp)
                                            ) else Modifier
                                        )
                                        .clickable { onCourseClick(c) },
                                ) {
                                    // 左侧色条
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
                                            color = pal.fg,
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
                                                color = pal.fg.copy(alpha = 0.85f),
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

                // 当前时间发光红线
                if (nowLineRatio != null) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val y = size.height * nowLineRatio
                        val leftX = 34.dp.toPx()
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

        Text(
            text = "♪ 课前 ${10} 分钟后台精准提醒 · 点空白格快速加课 · 点课程卡编辑",
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
            textAlign = TextAlign.Center,
            fontSize = 10.5.sp,
            color = Color(0xFF95749F),
        )
    }
}

@Composable
private fun TodayCourseTimeline(
    courses: List<CourseEntity>,
    onCourseClick: (CourseEntity) -> Unit,
    onAddClick: () -> Unit,
) {
    if (courses.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("今天没有排课哦，自由支配的一天 ♪", fontWeight = FontWeight.Bold, color = Color(0xFF5D3A69))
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
            Surface(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable { onCourseClick(c) },
                shape = RoundedCornerShape(18.dp),
                color = pal.bgTop.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, pal.accent.copy(alpha = 0.35f)),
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
                            color = pal.fg,
                        )
                        Text(
                            "%02d:%02d".format(c.endHour, c.endMinute),
                            fontSize = 11.sp,
                            color = pal.fg.copy(alpha = 0.72f),
                        )
                    }
                    Box(modifier = Modifier.width(3.dp).height(38.dp).clip(RoundedCornerShape(99.dp)).background(pal.accent))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(c.name, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = pal.fg)
                        val loc = c.location.ifBlank { "未填写教室" }
                        Text("第 ${c.startPeriod}–${c.endPeriod} 节 · $loc", fontSize = 12.sp, color = pal.fg.copy(alpha = 0.8f))
                    }
                }
            }
        }
    }
}

@Composable
private fun CourseEditorDialog(
    initial: CourseEntity?,
    defaultDay: Int,
    defaultStartPeriod: Int,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)?,
    onSave: (CourseEntity) -> Unit,
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var location by remember { mutableStateOf(initial?.location.orEmpty()) }
    var dow by remember { mutableIntStateOf(initial?.dayOfWeek ?: defaultDay.coerceIn(1, 7)) }
    var startP by remember { mutableIntStateOf(initial?.startPeriod ?: defaultStartPeriod.coerceIn(1, 9)) }
    var endP by remember { mutableIntStateOf(initial?.endPeriod ?: (defaultStartPeriod + 1).coerceIn(1, 10)) }
    var parity by remember { mutableIntStateOf(initial?.weekParity ?: 0) }
    var colorIdx by remember { mutableIntStateOf(initial?.colorIndex ?: (dow % COURSE_PALETTES.size)) }
    var err by remember { mutableStateOf<String?>(null) }

    val dayLabels = listOf("一", "二", "三", "四", "五", "六", "日")
    val parityLabels = listOf("每周", "单周", "双周")
    val (pStart, pEnd) = CampusPrefs.periodRangeTimes(startP, endP)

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
                    label = { Text("课程名称（如：高等数学）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = { Text("上课教室（如：三教204）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Text("星期", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF6B4776))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    dayLabels.forEachIndexed { idx, lb ->
                        val d = idx + 1
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { dow = d },
                            shape = RoundedCornerShape(10.dp),
                            color = if (dow == d) Color(0xFFEB72A8) else Color(0x18B57AE6),
                        ) {
                            Text(
                                text = lb,
                                modifier = Modifier.padding(vertical = 6.dp),
                                textAlign = TextAlign.Center,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (dow == d) Color.White else Color(0xFF5D3B6B),
                            )
                        }
                    }
                }

                // 节次选择
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "第 $startP–$endP 节（${pStart.startLabel()}–${pEnd.endLabel()}）",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF4B2856),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(onClick = {
                            startP = (startP - 1).coerceAtLeast(1)
                            if (endP < startP) endP = startP
                        }) { Text("早1节") }
                        TextButton(onClick = {
                            startP = (startP + 1).coerceAtMost(10)
                            if (endP < startP) endP = startP
                        }) { Text("晚1节") }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1 to "1节", 2 to "2节连堂", 3 to "3节大课").forEach { (len, lb) ->
                        val selected = (endP - startP + 1) == len
                        Surface(
                            modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable {
                                endP = (startP + len - 1).coerceAtMost(10)
                            },
                            shape = RoundedCornerShape(999.dp),
                            color = if (selected) Color(0xFFEB72A8) else Color(0x1CEB76AA),
                        ) {
                            Text(
                                lb,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) Color.White else Color(0xFF8B3363),
                            )
                        }
                    }
                }

                // 单双周 + 颜色
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    parityLabels.forEachIndexed { i, lb ->
                        Surface(
                            modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable { parity = i },
                            shape = RoundedCornerShape(999.dp),
                            color = if (parity == i) Color(0xFF9C6DE4) else Color(0x189C6DE4),
                        ) {
                            Text(
                                lb,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (parity == i) Color.White else Color(0xFF5D3A86),
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("晶格颜色", fontSize = 12.sp, color = Color(0xFF6B4776))
                    COURSE_PALETTES.forEachIndexed { idx, p ->
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(p.accent)
                                .then(
                                    if (colorIdx == idx) Modifier.border(2.5.dp, Color(0xFF321B3A), CircleShape)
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
                val (sTime, eTime) = CampusPrefs.periodRangeTimes(startP, endP)
                val entity = (initial ?: CourseEntity(
                    name = n,
                    dayOfWeek = dow,
                    startPeriod = startP,
                    endPeriod = endP,
                    startHour = sTime.startHour,
                    startMinute = sTime.startMinute,
                    endHour = eTime.endHour,
                    endMinute = eTime.endMinute,
                )).copy(
                    name = n,
                    location = location.trim(),
                    dayOfWeek = dow,
                    startPeriod = startP,
                    endPeriod = endP,
                    startHour = sTime.startHour,
                    startMinute = sTime.startMinute,
                    endHour = eTime.endHour,
                    endMinute = eTime.endMinute,
                    weekParity = parity,
                    colorIndex = colorIdx,
                )
                onSave(entity)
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
