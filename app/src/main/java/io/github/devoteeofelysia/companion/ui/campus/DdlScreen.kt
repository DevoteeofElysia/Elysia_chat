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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.devoteeofelysia.companion.CompanionApp
import io.github.devoteeofelysia.companion.campus.AlertMode
import io.github.devoteeofelysia.companion.campus.CalendarSyncManager
import io.github.devoteeofelysia.companion.campus.CampusAlarmScheduler
import io.github.devoteeofelysia.companion.data.db.DdlEntity
import io.github.devoteeofelysia.companion.exact.ExactAlarmScheduler
import io.github.devoteeofelysia.companion.pet.ElysiaPetOverlayService
import io.github.devoteeofelysia.companion.pet.PetTrigger
import io.github.devoteeofelysia.companion.ui.theme.ElysiaBackdrop
import io.github.devoteeofelysia.companion.ui.theme.LocalElysiaPalette
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 星晶 DDL 看板（v1.6.0 差异化重设计）：
 * - 顶部深莓紫 Hero 倒计时主卡 + 发光圆环进度
 * - 中间 7 天迷你日历同步条（彩色晶点标记有 DDL 的日期）
 * - 下方左侧日期标尺 + 发光竖线 + 菱形晶石垂直时间轴
 * - 手机自带系统日历双向自动协同 + 一键导入 + 后台精准保活自检
 */
@Composable
fun DdlScreen(
    onBack: () -> Unit,
    embedded: Boolean = false,
    subTabBar: (@Composable () -> Unit)? = null,
) {
    if (!embedded) {
        BackHandler(onBack = onBack)
    }

    val context = LocalContext.current
    val app = context.applicationContext as CompanionApp
    val ddlDao = app.container.db.ddlDao()
    val campusPrefs = app.container.campusPrefs
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    val allDdls by ddlDao.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    val campusCfg by campusPrefs.config.collectAsStateWithLifecycle()
    val alertPolicy by app.container.alertPolicy.policy.collectAsStateWithLifecycle()
    val palette = LocalElysiaPalette.current

    var hasCalPerm by remember { mutableStateOf(CalendarSyncManager.hasPermissions(context)) }
    var filterMode by remember { mutableIntStateOf(0) } // 0=待办, 1=日历同步, 2=已完成
    var selectedDate by remember { mutableStateOf<LocalDate?>(null) }
    var editingDdl by remember { mutableStateOf<DdlEntity?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var showKeepAliveDialog by remember { mutableStateOf(false) }
    var pendingImportAfterPerm by remember { mutableStateOf(false) }

    val calPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        hasCalPerm = grants.values.all { it } || CalendarSyncManager.hasPermissions(context)
        if (hasCalPerm && pendingImportAfterPerm) {
            pendingImportAfterPerm = false
            scope.launch {
                val count = withContext(Dispatchers.IO) {
                    CalendarSyncManager.importUpcomingEvents(context, ddlDao)
                }
                snackbar.showSnackbar(
                    if (count > 0) "已从手机日历导入 $count 条近期日程 ♪" else "手机日历里暂无新的近期日程哦～"
                )
            }
        } else if (hasCalPerm) {
            scope.launch { snackbar.showSnackbar("已开启手机系统日历自动协同 ♪") }
        } else {
            pendingImportAfterPerm = false
            scope.launch { snackbar.showSnackbar("未授予日历权限，DDL 仍会在应用内精准提醒") }
        }
    }

    val pendingList = remember(allDdls) { allDdls.filter { !it.done }.sortedBy { it.dueAt } }
    val heroDdl = pendingList.firstOrNull()
    val exactReady = remember { ExactAlarmScheduler.canScheduleExactAlarms(context) }

    val visibleList = remember(allDdls, filterMode, selectedDate) {
        val base = when (filterMode) {
            1 -> allDdls.filter { !it.done && it.calendarEventId != null }
            2 -> allDdls.filter { it.done }.sortedByDescending { it.dueAt }
            else -> allDdls.filter { !it.done }.sortedBy { it.dueAt }
        }
        val sel = selectedDate
        if (sel != null && filterMode != 2) {
            base.filter {
                Instant.ofEpochMilli(it.dueAt).atZone(ZoneId.systemDefault()).toLocalDate() == sel
            }
        } else {
            base
        }
    }

    fun toggleComplete(item: DdlEntity) {
        scope.launch {
            val nextDone = !item.done
            val updated = item.copy(done = nextDone)
            withContext(Dispatchers.IO) {
                val calId = if (campusCfg.autoSyncCalendar && hasCalPerm) {
                    CalendarSyncManager.upsertDdlToCalendar(context, updated)
                } else updated.calendarEventId
                val finalItem = updated.copy(calendarEventId = calId)
                ddlDao.update(finalItem)
                if (nextDone) {
                    CampusAlarmScheduler.cancelDdl(context, finalItem.id)
                } else {
                    CampusAlarmScheduler.scheduleDdl(context, finalItem)
                }
            }
            io.github.devoteeofelysia.companion.widget.EternalWidgetProvider.refreshAll(context)
            if (nextDone) {
                app.container.petStore.applyInteraction(affectionDelta = 10, moodDelta = 12)
                ElysiaPetOverlayService.notifyAppEvent(context, PetTrigger.STUDY_COMPLETE)
                snackbar.showSnackbar("太棒啦！划掉《${item.title}》，桌宠好感 +10 ♥")
            }
        }
    }

    fun deleteDdl(item: DdlEntity) {
        scope.launch {
            withContext(Dispatchers.IO) {
                CampusAlarmScheduler.cancelDdl(context, item.id)
                if (item.source == "manual" && item.calendarEventId != null && hasCalPerm) {
                    CalendarSyncManager.deleteFromCalendar(context, item.calendarEventId)
                }
                ddlDao.deleteById(item.id)
            }
            io.github.devoteeofelysia.companion.widget.EternalWidgetProvider.refreshAll(context)
            snackbar.showSnackbar("已删除《${item.title}》")
        }
    }

    fun triggerCalendarImport() {
        if (!CalendarSyncManager.hasPermissions(context)) {
            pendingImportAfterPerm = true
            calPermLauncher.launch(
                arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
            )
            return
        }
        scope.launch {
            val count = withContext(Dispatchers.IO) {
                CalendarSyncManager.importUpcomingEvents(context, ddlDao)
            }
            io.github.devoteeofelysia.companion.widget.EternalWidgetProvider.refreshAll(context)
            snackbar.showSnackbar(
                if (count > 0) "已从手机自带日历导入 $count 条日程并开启精准提醒 ♪"
                else "未来 30 天内没有新的日历日程需要导入～"
            )
        }
    }

    ElysiaBackdrop {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
                Column {
                    DdlTopBar(
                        pendingCount = pendingList.size,
                        calendarSynced = hasCalPerm && campusCfg.autoSyncCalendar,
                        onBack = onBack,
                        onSyncChipClick = {
                            if (!hasCalPerm) {
                                calPermLauncher.launch(
                                    arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
                                )
                            } else {
                                campusPrefs.update { it.copy(autoSyncCalendar = !it.autoSyncCalendar) }
                            }
                        },
                        onAddClick = {
                            editingDdl = null
                            showEditor = true
                        },
                    )
                    subTabBar?.invoke()
                }
            },
            bottomBar = {
                DdlBottomDock(
                    meetingSilent = alertPolicy.meetingSilentMode,
                    onImportCalendar = { triggerCalendarImport() },
                    onOpenKeepAlive = { showKeepAliveDialog = true },
                )
            },
        ) { inner ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(inner),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // 1. 深莓紫渐变 Hero 倒计时主卡
                item(key = "hero") {
                    HeroCountdownCard(
                        hero = heroDdl,
                        exactReady = exactReady,
                        onComplete = { heroDdl?.let(::toggleComplete) },
                        onAddFirst = {
                            editingDdl = null
                            showEditor = true
                        },
                    )
                }

                // 2. 本周 7 天迷你日历条（彩色晶点标记每日 DDL）
                item(key = "cal_strip") {
                    WeekCalendarStrip(
                        pendingDdls = pendingList,
                        selectedDate = selectedDate,
                        onSelectDate = { d ->
                            selectedDate = if (selectedDate == d) null else d
                        },
                    )
                }

                // 3. 时间轴标题 + 极简筛选胶囊
                item(key = "tl_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val headerText = if (selectedDate != null) {
                            "✦ ${selectedDate!!.monthValue}/${selectedDate!!.dayOfMonth} 截止项"
                        } else {
                            "✦ 截止时间轴"
                        }
                        Text(
                            text = headerText,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = palette.subtitleColor,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChipPill("待办 ${pendingList.size}", filterMode == 0) {
                                filterMode = 0
                                selectedDate = null
                            }
                            FilterChipPill("日历同步", filterMode == 1) {
                                filterMode = 1
                                selectedDate = null
                            }
                            FilterChipPill("已完成", filterMode == 2) {
                                filterMode = 2
                                selectedDate = null
                            }
                        }
                    }
                }

                // 4. 垂直发光菱形晶石时间轴
                if (visibleList.isEmpty()) {
                    item(key = "empty") {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            color = palette.cardBg,
                            border = BorderStroke(1.dp, palette.cardBorder),
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 26.dp, horizontal = 18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = if (filterMode == 2) "还没有划掉的 DDL 呢♪" else "这一段干干净净的，好安心呀♪",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "点右上角「+」添加死线，或点下方从手机日历一键导入",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                } else {
                    items(visibleList, key = { it.id }) { item ->
                        TimelineDdlRow(
                            item = item,
                            isFirst = item.id == visibleList.first().id,
                            isLast = item.id == visibleList.last().id,
                            onToggleDone = { toggleComplete(item) },
                            onClick = {
                                editingDdl = item
                                showEditor = true
                            },
                        )
                    }
                }

                item { Spacer(Modifier.height(8.dp)) }
            }
        }
    }

    if (showEditor) {
        DdlEditorDialog(
            initial = editingDdl,
            defaultSyncCalendar = campusCfg.autoSyncCalendar && hasCalPerm,
            defaultAlertMode = alertPolicy.ddlDefaultMode,
            hasCalPerm = hasCalPerm,
            onDismiss = { showEditor = false },
            onDelete = editingDdl?.let { target ->
                {
                    showEditor = false
                    deleteDdl(target)
                }
            },
            onSave = { title, course, dueAtMillis, syncToCal, alertMode ->
                showEditor = false
                scope.launch {
                    val savedMsg = withContext(Dispatchers.IO) {
                        val base = (editingDdl ?: DdlEntity(title = title, dueAt = dueAtMillis)).copy(
                            title = title,
                            course = course,
                            dueAt = dueAtMillis,
                            reminded24h = false,
                            reminded3h = false,
                            ringAtDue = alertMode == AlertMode.RING,
                            alertMode = alertMode,
                        )
                        val rowId = if (base.id == 0L) ddlDao.insert(base) else {
                            ddlDao.update(base)
                            base.id
                        }
                        var saved = ddlDao.byId(rowId) ?: base.copy(id = rowId)
                        if (syncToCal && CalendarSyncManager.hasPermissions(context)) {
                            val calId = CalendarSyncManager.upsertDdlToCalendar(context, saved)
                            if (calId != saved.calendarEventId) {
                                saved = saved.copy(calendarEventId = calId)
                                ddlDao.update(saved)
                            }
                        }
                        CampusAlarmScheduler.scheduleDdl(context, saved)
                        io.github.devoteeofelysia.companion.widget.EternalWidgetProvider.refreshAll(context)
                        val modeStr = AlertMode.label(alertPolicy.effectiveMode(alertMode))
                        if (saved.calendarEventId != null) {
                            "已保存《$title》（$modeStr · 已同步手机日历）♪"
                        } else {
                            "已保存《$title》（提醒方式：$modeStr）♪"
                        }
                    }
                    snackbar.showSnackbar(savedMsg)
                }
            },
        )
    }

    if (showKeepAliveDialog) {
        KeepAliveCheckDialog(
            onDismiss = { showKeepAliveDialog = false },
        )
    }
}

@Composable
private fun DdlTopBar(
    pendingCount: Int,
    calendarSynced: Boolean,
    onBack: () -> Unit,
    onSyncChipClick: () -> Unit,
    onAddClick: () -> Unit,
) {
    val palette = LocalElysiaPalette.current
    val month = LocalDate.now().monthValue
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Text("←", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = palette.iconChipTint)
            }
            Spacer(Modifier.width(4.dp))
            Column {
                Text(
                    text = "流光日程 ♪",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "${month}月 · 剩余 $pendingCount 项未完成",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.subtitleColor,
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onSyncChipClick),
                shape = RoundedCornerShape(999.dp),
                color = if (calendarSynced) Color(0x1F26B385) else Color(0x1AE872A8),
                border = BorderStroke(
                    1.dp,
                    if (calendarSynced) Color(0x5526B385) else Color(0x45E872A8),
                ),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (calendarSynced) Color(0xFF22A87C) else Color(0xFFDF5E96))
                    )
                    Text(
                        text = if (calendarSynced) "系统日历已同步" else "开启日历同步",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            calendarSynced && palette.isDark -> Color(0xFF7BE8C4)
                            calendarSynced -> Color(0xFF1A6D53)
                            palette.isDark -> Color(0xFFFFB2D8)
                            else -> Color(0xFFA8346D)
                        },
                    )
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
private fun HeroCountdownCard(
    hero: DdlEntity?,
    exactReady: Boolean,
    onComplete: () -> Unit,
    onAddFirst: () -> Unit,
) {
    val heroBrush = Brush.linearGradient(
        colors = listOf(Color(0xFF321C44), Color(0xFF5A2C69), Color(0xFFA64782)),
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(heroBrush)
            .padding(horizontal = 18.dp, vertical = 16.dp),
    ) {
        if (hero == null) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.White.copy(alpha = 0.16f),
                    ) {
                        Text(
                            text = "✦ 全部清零啦",
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                    }
                    Text(
                        text = if (exactReady) "● 精准闹钟就绪" else "○ 待开精准权限",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF9CF2D5),
                    )
                }
                Text(
                    text = "眼下没有紧急 DDL 追着你跑哦 ♪",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                )
                Text(
                    text = "可以新建一条作业/考试死线，会自动同步进手机自带日历，并在截止前 24h / 3h 后台提醒你。",
                    fontSize = 12.sp,
                    color = Color(0xFFEBD9F2),
                    lineHeight = 18.sp,
                )
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(onClick = onAddFirst),
                    shape = RoundedCornerShape(999.dp),
                    color = Color.White,
                ) {
                    Text(
                        text = "+ 新建第一条流光日程 ♪",
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF7B2B6A),
                    )
                }
            }
        } else {
            val now = System.currentTimeMillis()
            val remainMs = (hero.dueAt - now).coerceAtLeast(0L)
            val totalHours = remainMs / 3_600_000L
            val days = totalHours / 24L
            val hours = totalHours % 24L
            val mins = (remainMs % 3_600_000L) / 60_000L
            val (ringBig, ringSmall) = when {
                remainMs == 0L -> "已逾期" to "快收尾"
                days >= 1L -> "${days}天" to "${hours}小时"
                totalHours >= 1L -> "${totalHours}h" to "${mins}分钟"
                else -> "${mins}m" to "马上截止"
            }
            // 越临近截止，发光环越满（按 7 天满刻度）
            val urgencySweep = (1f - (remainMs.toFloat() / (7f * 86_400_000f)).coerceIn(0f, 1f))
                .coerceIn(0.14f, 0.98f)
            val dueText = formatDueFriendly(hero.dueAt)

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.White.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                    ) {
                        val tag = if (hero.course.isNotBlank()) "🔥 最近死线 · ${hero.course}" else "🔥 最近死线"
                        Text(
                            text = tag,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                    }
                    Text(
                        text = if (exactReady) "● 精准闹钟就绪" else "○ 待开精准权限",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF9CF2D5),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = hero.title,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(5.dp))
                        val calNote = if (hero.calendarEventId != null) " · 已写入系统日历" else ""
                        Text(
                            text = "$dueText 截止$calNote\n提前 24h / 3h 后台仿短信提醒",
                            fontSize = 11.5.sp,
                            color = Color(0xE8FFE8F4),
                            lineHeight = 16.sp,
                        )
                    }

                    // 发光倒计时圆环
                    Box(
                        modifier = Modifier.size(78.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val stroke = 5.5.dp.toPx()
                            val inset = stroke / 2f
                            val arcSize = Size(size.width - stroke, size.height - stroke)
                            drawArc(
                                color = Color.White.copy(alpha = 0.16f),
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = arcSize,
                                style = Stroke(width = stroke),
                            )
                            drawArc(
                                color = Color(0xFFFFA3D0),
                                startAngle = -90f,
                                sweepAngle = 360f * urgencySweep,
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = arcSize,
                                style = Stroke(width = stroke, cap = StrokeCap.Round),
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = ringBig,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                            )
                            Text(
                                text = ringSmall,
                                fontSize = 9.5.sp,
                                color = Color(0xE6FFE6F3),
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(Color.White.copy(alpha = 0.14f))
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "✨ 划掉后桌宠吹号庆祝 +10♥",
                        fontSize = 11.sp,
                        color = Color(0xE6FFE6F4),
                    )
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(onClick = onComplete),
                        shape = RoundedCornerShape(999.dp),
                        color = Color.White,
                    ) {
                        Text(
                            text = "✓ 标为完成",
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF7C2B6B),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WeekCalendarStrip(
    pendingDdls: List<DdlEntity>,
    selectedDate: LocalDate?,
    onSelectDate: (LocalDate) -> Unit,
) {
    val today = remember { LocalDate.now() }
    val monday = remember(today) { today.with(DayOfWeek.MONDAY) }
    val weekDays = remember(monday) { (0..6).map { monday.plusDays(it.toLong()) } }
    val labels = listOf("一", "二", "三", "四", "五", "六", "日")

    val byDate = remember(pendingDdls) {
        pendingDdls.groupBy {
            Instant.ofEpochMilli(it.dueAt).atZone(ZoneId.systemDefault()).toLocalDate()
        }
    }

    val palette = LocalElysiaPalette.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = palette.cardBg,
        border = BorderStroke(1.dp, palette.cardBorder),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            weekDays.forEachIndexed { idx, day ->
                val isToday = day == today
                val isSelected = day == selectedDate
                val dayItems = byDate[day].orEmpty()
                val mod = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(13.dp))
                    .then(
                        when {
                            isSelected -> Modifier.background(Color(0xFF3E224C))
                            isToday -> Modifier.background(
                                Brush.linearGradient(listOf(Color(0xFFEE74AA), Color(0xFFBA7EE7)))
                            )
                            else -> Modifier
                        }
                    )
                    .clickable { onSelectDate(day) }
                    .padding(vertical = 6.dp)

                Column(
                    modifier = mod,
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    val fg = if (isToday || isSelected) Color.White else MaterialTheme.colorScheme.onSurface
                    Text(
                        text = labels[idx],
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = fg.copy(alpha = 0.78f),
                    )
                    Text(
                        text = day.dayOfMonth.toString(),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = fg,
                    )
                    Row(
                        modifier = Modifier.height(6.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        dayItems.take(3).forEachIndexed { i, d ->
                            val dotColor = when {
                                isToday || isSelected -> Color.White
                                d.source == "calendar" -> Color(0xFF2DB286)
                                i == 0 -> Color(0xFFE84F7A)
                                else -> Color(0xFF9C6DE4)
                            }
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(dotColor)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterChipPill(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(999.dp),
        color = if (selected) Color(0x28EB76AA) else Color.Transparent,
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) Color(0xFFA6366E) else Color(0xFF8A6E94),
        )
    }
}

@Composable
private fun TimelineDdlRow(
    item: DdlEntity,
    isFirst: Boolean,
    isLast: Boolean,
    onToggleDone: () -> Unit,
    onClick: () -> Unit,
) {
    val zdt = remember(item.dueAt) {
        Instant.ofEpochMilli(item.dueAt).atZone(ZoneId.systemDefault())
    }
    val dateStr = "${zdt.monthValue}/${zdt.dayOfMonth}"
    val weekStr = when (zdt.dayOfWeek) {
        DayOfWeek.MONDAY -> "周一"
        DayOfWeek.TUESDAY -> "周二"
        DayOfWeek.WEDNESDAY -> "周三"
        DayOfWeek.THURSDAY -> "周四"
        DayOfWeek.FRIDAY -> "周五"
        DayOfWeek.SATURDAY -> "周六"
        DayOfWeek.SUNDAY -> "周日"
    }
    val timeStr = "%02d:%02d".format(zdt.hour, zdt.minute)
    val remainHours = ((item.dueAt - System.currentTimeMillis()) / 3_600_000L)
    val isUrgent = !item.done && remainHours <= 36L

    val nodeColor = when {
        item.done -> Color(0xFFBBA8C4)
        isUrgent -> Color(0xFFE84F7A)
        item.source == "calendar" -> Color(0xFF2DB286)
        remainHours <= 96L -> Color(0xFF9C6DE4)
        else -> Color(0xFF56A5EA)
    }

    val palette = LocalElysiaPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 左侧日期标尺
        Column(
            modifier = Modifier.width(46.dp),
            horizontalAlignment = Alignment.End,
        ) {
            Text(
                text = dateStr,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (item.done) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = weekStr,
                fontSize = 10.sp,
                color = palette.subtitleColor,
            )
        }

        Spacer(Modifier.width(10.dp))

        // 中间发光时间竖线 + 菱形晶石节点
        Box(
            modifier = Modifier.width(16.dp).height(64.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val topY = if (isFirst) size.height / 2f else 0f
                val botY = if (isLast) size.height / 2f else size.height
                drawLine(
                    brush = Brush.verticalGradient(listOf(Color(0xFFEB689E), Color(0xFFB880E6))),
                    start = Offset(cx, topY),
                    end = Offset(cx, botY),
                    strokeWidth = 2.dp.toPx(),
                )
            }
            Box(
                modifier = Modifier
                    .size(11.dp)
                    .rotate(45f)
                    .clip(RoundedCornerShape(2.5.dp))
                    .background(nodeColor)
                    .border(2.dp, Color.White, RoundedCornerShape(2.5.dp))
            )
        }

        Spacer(Modifier.width(8.dp))

        // 右侧轻量通透任务条
        Surface(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(15.dp))
                .clickable(onClick = onClick),
            shape = RoundedCornerShape(15.dp),
            color = when {
                item.done -> palette.cardBg.copy(alpha = 0.6f)
                isUrgent && palette.isDark -> Color(0xFF3B1E38)
                isUrgent -> Color(0xFFFDF2F6)
                else -> palette.cardBg
            },
            border = BorderStroke(
                1.dp,
                if (isUrgent) Color(0x55E5587D) else palette.cardBorder,
            ),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = item.title,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (item.done) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface,
                        textDecoration = if (item.done) TextDecoration.LineThrough else TextDecoration.None,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(3.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val coursePart = if (item.course.isNotBlank()) " · ${item.course}" else ""
                        Text(
                            text = "$timeStr 截止$coursePart",
                            fontSize = 10.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (!item.done) {
                            when (item.alertMode) {
                                AlertMode.OFF -> MiniBadge("🔇 不提醒", Color(0x20888888), Color(0xFF7B7380))
                                AlertMode.SILENT -> MiniBadge("🔕 静默", Color(0x205A9BE0), Color(0xFF2B67A8))
                                AlertMode.RING -> MiniBadge("🔔 响铃", Color(0x22B46CE6), Color(0xFF6B2CA0))
                            }
                        }
                        if (isUrgent) {
                            MiniBadge(
                                text = if (remainHours <= 0) "已逾期" else "剩 ${remainHours}h",
                                bg = Color(0x24E84F7A),
                                fg = Color(0xFFC42D5A),
                            )
                        } else if (item.source == "calendar") {
                            MiniBadge("日历导入", Color(0x222DB286), Color(0xFF1E775A))
                        } else if (item.calendarEventId != null) {
                            MiniBadge("已同步日历", Color(0x202DB286), Color(0xFF1E775A))
                        }
                    }
                }

                // 圆形勾选按钮
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(if (item.done) Color(0xFFEB72A8) else Color.Transparent)
                        .border(
                            width = 2.dp,
                            color = when {
                                item.done -> Color(0xFFEB72A8)
                                isUrgent -> Color(0xFFE3567B)
                                else -> Color(0xFFD58DB2)
                            },
                            shape = CircleShape,
                        )
                        .clickable(onClick = onToggleDone),
                    contentAlignment = Alignment.Center,
                ) {
                    if (item.done) {
                        Text("✓", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniBadge(text: String, bg: Color, fg: Color) {
    Surface(shape = RoundedCornerShape(6.dp), color = bg) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            color = fg,
        )
    }
}

@Composable
private fun DdlBottomDock(
    meetingSilent: Boolean,
    onImportCalendar: () -> Unit,
    onOpenKeepAlive: () -> Unit,
) {
    val palette = LocalElysiaPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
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
                text = "📅 从手机日历导入",
                modifier = Modifier.padding(vertical = 11.dp).fillMaxWidth(),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = if (palette.isDark) palette.pillPinkFg else Color(0xFF6B3B73),
            )
        }
        Surface(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(14.dp))
                .clickable(onClick = onOpenKeepAlive),
            shape = RoundedCornerShape(14.dp),
            color = if (meetingSilent) palette.pillTealBg else palette.cardBg,
            border = BorderStroke(1.dp, palette.cardBorder),
        ) {
            Text(
                text = if (meetingSilent) "☾ 静谧免打扰中" else "🔔 提醒方式与保活",
                modifier = Modifier.padding(vertical = 11.dp).fillMaxWidth(),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = when {
                    meetingSilent -> palette.pillTealFg
                    palette.isDark -> palette.pillPurpleFg
                    else -> Color(0xFF6B3B73)
                },
            )
        }
    }
}

@Composable
private fun DdlEditorDialog(
    initial: DdlEntity?,
    defaultSyncCalendar: Boolean,
    defaultAlertMode: Int,
    hasCalPerm: Boolean,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)?,
    onSave: (title: String, course: String, dueAtMillis: Long, syncToCal: Boolean, alertMode: Int) -> Unit,
) {
    val initZdt = remember(initial) {
        if (initial != null) {
            Instant.ofEpochMilli(initial.dueAt).atZone(ZoneId.systemDefault()).toLocalDateTime()
        } else {
            LocalDateTime.of(LocalDate.now().plusDays(1), LocalTime.of(23, 59))
        }
    }

    var title by remember { mutableStateOf(initial?.title.orEmpty()) }
    var course by remember { mutableStateOf(initial?.course.orEmpty()) }
    var dateText by remember { mutableStateOf(initZdt.toLocalDate().format(DateTimeFormatter.ISO_LOCAL_DATE)) }
    var timeText by remember { mutableStateOf("%02d:%02d".format(initZdt.hour, initZdt.minute)) }
    var syncCal by remember { mutableStateOf(defaultSyncCalendar) }
    var alertMode by remember {
        mutableIntStateOf(
            initial?.let { if (it.ringAtDue) AlertMode.RING else it.alertMode } ?: defaultAlertMode
        )
    }
    var err by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (initial == null) "新建流光日程 ♪" else "编辑流光日程 ♪",
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; err = null },
                    label = { Text("任务名称（如：数据结构实验报告）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = course,
                    onValueChange = { course = it },
                    label = { Text("课程 / 分类（可选）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                // 快捷截止时间预设
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    QuickDatePreset("今晚") {
                        dateText = LocalDate.now().toString(); timeText = "23:59"
                    }
                    QuickDatePreset("明晚") {
                        dateText = LocalDate.now().plusDays(1).toString(); timeText = "23:59"
                    }
                    QuickDatePreset("3天后") {
                        dateText = LocalDate.now().plusDays(3).toString(); timeText = "22:00"
                    }
                    QuickDatePreset("7天后") {
                        dateText = LocalDate.now().plusDays(7).toString(); timeText = "22:00"
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = dateText,
                        onValueChange = { dateText = it; err = null },
                        label = { Text("截止日期") },
                        singleLine = true,
                        modifier = Modifier.weight(1.3f),
                    )
                    OutlinedTextField(
                        value = timeText,
                        onValueChange = { timeText = it; err = null },
                        label = { Text("时间") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("同步写入手机自带日历", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text(
                            if (hasCalPerm) "自动写入日程与提醒" else "请先在顶部点「开启日历同步」授权",
                            fontSize = 11.sp,
                            color = Color(0xFF8A6994),
                        )
                    }
                    Switch(
                        checked = syncCal && hasCalPerm,
                        enabled = hasCalPerm,
                        onCheckedChange = { syncCal = it },
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("本条日程提醒方式", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        listOf(
                            AlertMode.OFF to "🔇 关",
                            AlertMode.SILENT to "🔕 静默",
                            AlertMode.VIBRATE to "📳 震动",
                            AlertMode.RING to "🔔 响铃",
                        ).forEach { (mode, lb) ->
                            val selected = alertMode == mode
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { alertMode = mode },
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) Color(0xFFEB72A8) else Color(0x20B57AE6),
                            ) {
                                Text(
                                    text = lb,
                                    modifier = Modifier.padding(vertical = 7.dp),
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                    Text(
                        text = when (alertMode) {
                            AlertMode.OFF -> "完全不发通知，仅在日程列表与日历中查看"
                            AlertMode.SILENT -> "开会/上课安全：静默通知栏，绝不响铃也不震动"
                            AlertMode.VIBRATE -> "提前 24h/3h 轻震动横幅提醒，不放铃声"
                            else -> "提前 24h/3h 横幅 + 到点全屏响铃 30 秒（会议静音下自动静默）"
                        },
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                err?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val t = title.trim()
                if (t.isBlank()) {
                    err = "先写个任务名字吧♪"
                    return@TextButton
                }
                val parsedDate = runCatching { LocalDate.parse(dateText.trim()) }.getOrNull()
                val parts = timeText.trim().split(":")
                val h = parts.getOrNull(0)?.toIntOrNull()
                val m = parts.getOrNull(1)?.toIntOrNull()
                if (parsedDate == null || h == null || m == null || h !in 0..23 || m !in 0..59) {
                    err = "日期请用 YYYY-MM-DD，时间用 HH:mm"
                    return@TextButton
                }
                val dueMillis = LocalDateTime.of(parsedDate, LocalTime.of(h, m))
                    .atZone(ZoneId.systemDefault())
                    .toInstant()
                    .toEpochMilli()
                onSave(t, course.trim(), dueMillis, syncCal, alertMode)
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

@Composable
private fun QuickDatePreset(label: String, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable(onClick = onClick),
        shape = RoundedCornerShape(999.dp),
        color = Color(0x22EB76AA),
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFFA0366B),
        )
    }
}

@Composable
fun KeepAliveCheckDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as CompanionApp
    val alertPolicy by app.container.alertPolicy.policy.collectAsStateWithLifecycle()
    val exactOk = ExactAlarmScheduler.canScheduleExactAlarms(context)
    val batteryOk = ExactAlarmScheduler.isIgnoringBatteryOptimizations(context)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("提醒方式与后台保活 ♪", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (alertPolicy.meetingSilentMode) Color(0x1E26B385) else Color(0x16EB72A8),
                    border = BorderStroke(1.dp, Color(0x38D472A2)),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("☾ 会议 / 上课静谧模式", fontSize = 13.sp, fontWeight = FontWeight.Bold)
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
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("截止前 24 小时预告", fontSize = 12.5.sp)
                    Switch(
                        checked = alertPolicy.ddlRemind24h,
                        onCheckedChange = { v -> app.container.alertPolicy.update { it.copy(ddlRemind24h = v) } },
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("截止前 3 小时冲刺提醒", fontSize = 12.5.sp)
                    Switch(
                        checked = alertPolicy.ddlRemind3h,
                        onCheckedChange = { v -> app.container.alertPolicy.update { it.copy(ddlRemind3h = v) } },
                    )
                }
                StatusActionRow(
                    title = "1. 系统精准闹钟权限",
                    ok = exactOk,
                    okText = "已就绪",
                    actionText = "去开启",
                    onClick = { ExactAlarmScheduler.openExactAlarmSettings(context) },
                )
                StatusActionRow(
                    title = "2. 忽略电池省电限制",
                    ok = batteryOk,
                    okText = "已放行",
                    actionText = "一键放行",
                    onClick = { ExactAlarmScheduler.openBatteryOptimizationSettings(context) },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("知道了 ♪") }
        },
    )
}

@Composable
private fun StatusActionRow(
    title: String,
    ok: Boolean,
    okText: String,
    actionText: String,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (ok) Color(0x1626B385) else Color(0x1AE85884),
        border = BorderStroke(1.dp, if (ok) Color(0x4426B385) else Color(0x44E85884)),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(title, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF3A2242))
            if (ok) {
                Text("✓ $okText", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1A7A5B))
            } else {
                TextButton(onClick = onClick) {
                    Text(actionText, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private fun formatDueFriendly(dueAtMillis: Long): String {
    val zdt = Instant.ofEpochMilli(dueAtMillis).atZone(ZoneId.systemDefault())
    val today = LocalDate.now()
    val days = ChronoUnit.DAYS.between(today, zdt.toLocalDate())
    val t = "%02d:%02d".format(zdt.hour, zdt.minute)
    return when (days) {
        0L -> "今天 $t"
        1L -> "明天 $t"
        2L -> "后天 $t"
        else -> "${zdt.monthValue}月${zdt.dayOfMonth}日 $t"
    }
}
