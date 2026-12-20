package io.github.devoteeofelysia.companion.ui.campus

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.devoteeofelysia.companion.CompanionApp
import io.github.devoteeofelysia.companion.campus.GpaCalculator
import io.github.devoteeofelysia.companion.campus.GpaScale
import io.github.devoteeofelysia.companion.campus.TargetGpaAdvice
import io.github.devoteeofelysia.companion.data.db.CourseGradeEntity
import io.github.devoteeofelysia.companion.ui.theme.ElysiaAvatar
import io.github.devoteeofelysia.companion.ui.theme.ElysiaBackdrop
import io.github.devoteeofelysia.companion.ui.theme.ElysiaGlassCard
import io.github.devoteeofelysia.companion.ui.theme.ElysiaGradientPillButton
import io.github.devoteeofelysia.companion.ui.theme.ElysiaIconChip
import io.github.devoteeofelysia.companion.ui.theme.ElysiaIcons
import io.github.devoteeofelysia.companion.ui.theme.ElysiaPillBadge
import io.github.devoteeofelysia.companion.ui.theme.ElysiaTopBar
import io.github.devoteeofelysia.companion.ui.theme.IrisPurple
import io.github.devoteeofelysia.companion.ui.theme.LocalElysiaPalette
import io.github.devoteeofelysia.companion.ui.theme.PinkPrimary
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 大学生学业成长中心（v1.8.0）：
 * - Tab 0：学分绩点 GPA 实时测算 + 一键从「时光课表」导入课程 + 目标绩点反推模拟器
 * - Tab 1：综合学业成长周报（专注时长、连续打卡、流光日程、爱莉抽背、生活费节奏与爱莉点评）
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GpaReportScreen(onBack: () -> Unit) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val app = context.applicationContext as CompanionApp
    val db = app.container.db
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val palette = LocalElysiaPalette.current

    val grades by remember(db) { db.courseGradeDao().observeAll() }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val ddls by remember(db) { db.ddlDao().observeAll() }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val flashcardCount by remember(db) { db.flashcardDao().observeCount() }
        .collectAsStateWithLifecycle(initialValue = 0)
    val monthKey = remember { LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM")) }
    val monthExpense by remember(db, monthKey) { db.expenseDao().observeMonthTotal(monthKey) }
        .collectAsStateWithLifecycle(initialValue = 0.0)
    val studyState by app.container.studyStore.state.collectAsStateWithLifecycle()
    val lifeCfg by app.container.lifeGuardPrefs.config.collectAsStateWithLifecycle()

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var scaleIndex by rememberSaveable { mutableIntStateOf(0) }
    val scale = GpaScale.entries[scaleIndex.coerceIn(0, GpaScale.entries.lastIndex)]
    val summary = remember(grades, scale) { GpaCalculator.summarize(grades, scale) }

    var editing by remember { mutableStateOf<CourseGradeEntity?>(null) }
    var showEditor by remember { mutableStateOf(false) }

    // 目标绩点推演输入
    var targetGpaText by rememberSaveable { mutableStateOf("3.80") }
    var remCreditsText by rememberSaveable { mutableStateOf("12.0") }

    ElysiaBackdrop {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
                ElysiaTopBar(
                    title = "学业成长",
                    subtitle = if (selectedTab == 0) "学分绩点与目标分数推演" else "专注、日程与生活节奏一览",
                    leading = {
                        ElysiaIconChip(onClick = onBack) { tint ->
                            ElysiaIcons.Back(tint)
                        }
                    },
                    trailing = {
                        if (selectedTab == 0) {
                            ElysiaGradientPillButton(
                                text = "＋ 记一科",
                                onClick = {
                                    editing = null
                                    showEditor = true
                                },
                                horizontalPadding = 12.dp,
                                verticalPadding = 6.dp,
                            )
                        }
                    },
                )
            },
        ) { inner ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(inner),
            ) {
                // 双页签胶囊
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    shape = RoundedCornerShape(22.dp),
                    color = palette.capsuleBg,
                    border = BorderStroke(1.dp, palette.capsuleBorder),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        GrowthTabPill("绩点测算", selectedTab == 0, { selectedTab = 0 }, Modifier.weight(1f))
                        GrowthTabPill("成长周报", selectedTab == 1, { selectedTab = 1 }, Modifier.weight(1f))
                    }
                }

                if (selectedTab == 0) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        // 1. 深紫晶石 GPA 仪表盘 Hero 卡
                        item(key = "gpa_hero") {
                            val ratio = (summary.gpa / scale.maxGpa).toFloat().coerceIn(0f, 1f)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(26.dp))
                                    .background(
                                        Brush.linearGradient(
                                            listOf(Color(0xFF1F1536), Color(0xFF3E2059), Color(0xFF6E3068))
                                        )
                                    )
                                    .padding(18.dp),
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "✦ 当前综合绩点（${scale.label}）",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color(0xFFFFB7DC),
                                                fontWeight = FontWeight.Bold,
                                            )
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = String.format(Locale.US, "%.2f", summary.gpa),
                                                fontSize = 40.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color(0xFFFFF6FB),
                                            )
                                            Text(
                                                text = "加权均分 ${String.format(Locale.US, "%.1f", summary.weightedAvg)} · 已录 ${summary.courseCount} 科 · ${String.format(Locale.US, "%.1f", summary.totalCredits)} 学分",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color(0xFFE6C8E8),
                                            )
                                        }
                                        Box(
                                            modifier = Modifier.size(86.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Canvas(modifier = Modifier.fillMaxSize()) {
                                                val stroke = 8.dp.toPx()
                                                val inset = stroke / 2f
                                                val arcSize = Size(size.width - stroke, size.height - stroke)
                                                drawArc(
                                                    color = Color.White.copy(alpha = 0.14f),
                                                    startAngle = 0f,
                                                    sweepAngle = 360f,
                                                    useCenter = false,
                                                    topLeft = Offset(inset, inset),
                                                    size = arcSize,
                                                    style = Stroke(stroke),
                                                )
                                                drawArc(
                                                    brush = Brush.sweepGradient(
                                                        listOf(Color(0xFFFF8EC5), Color(0xFFAF84F8), Color(0xFFFF8EC5))
                                                    ),
                                                    startAngle = -90f,
                                                    sweepAngle = 360f * ratio,
                                                    useCenter = false,
                                                    topLeft = Offset(inset, inset),
                                                    size = arcSize,
                                                    style = Stroke(stroke, cap = StrokeCap.Round),
                                                )
                                            }
                                            Text(
                                                text = "${(ratio * 100).toInt()}%",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color(0xFFFFE5F2),
                                            )
                                        }
                                    }

                                    // 绩点制式切换胶囊
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        GpaScale.entries.forEachIndexed { idx, s ->
                                            val active = idx == scaleIndex
                                            Surface(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .clickable { scaleIndex = idx },
                                                shape = RoundedCornerShape(12.dp),
                                                color = if (active) Color(0xFFEB72A8) else Color.White.copy(alpha = 0.12f),
                                            ) {
                                                Text(
                                                    text = s.label,
                                                    modifier = Modifier.padding(vertical = 7.dp),
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (active) Color.White else Color(0xFFF3D8EE),
                                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 2. 一键从「时光课表」导入课程
                        item(key = "import_timetable") {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable {
                                        scope.launch {
                                            val added = withContext(Dispatchers.IO) {
                                                val existing = db.courseGradeDao().listAll()
                                                    .map { it.name.trim() }
                                                    .toSet()
                                                val uniqueCourses = db.courseDao().listAll()
                                                    .map { it.name.trim() }
                                                    .filter { it.isNotBlank() && it !in existing }
                                                    .distinct()
                                                uniqueCourses.forEach { courseName ->
                                                    db.courseGradeDao().insert(
                                                        CourseGradeEntity(
                                                            name = courseName,
                                                            credits = 2.0,
                                                            score = 88.0,
                                                            semester = "本学期",
                                                            isEstimated = true,
                                                        )
                                                    )
                                                }
                                                uniqueCourses.size
                                            }
                                            snackbar.showSnackbar(
                                                if (added > 0) "已从「时光课表」导入 $added 门课程（默认预估 88 分，点卡片即可修改）♪"
                                                else "课表里的课程都已在成绩单里啦，或者可以先在「时光课表」里导入课表哦～"
                                            )
                                        }
                                    },
                                shape = RoundedCornerShape(18.dp),
                                color = palette.pillPinkBg,
                                border = BorderStroke(1.dp, palette.cardBorder),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = "✦ 一键从「时光课表」导入本学期课程",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = palette.pillPinkFg,
                                        )
                                        Text(
                                            text = "自动去重，导入后点课程即可微调学分和预估/实考分数",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Text("导入 →", fontWeight = FontWeight.Bold, color = palette.pillPinkFg, fontSize = 12.sp)
                                }
                            }
                        }

                        // 3. 目标绩点反推模拟器
                        item(key = "target_solver") {
                            val targetVal = targetGpaText.toDoubleOrNull() ?: 3.8
                            val remVal = remCreditsText.toDoubleOrNull() ?: 12.0
                            val advice = remember(summary, targetVal, remVal, scale) {
                                GpaCalculator.solveTargetGpa(
                                    currentCredits = summary.totalCredits,
                                    currentGpa = summary.gpa,
                                    remainingCredits = remVal,
                                    targetGpa = targetVal,
                                    scale = scale,
                                )
                            }
                            ElysiaGlassCard {
                                Text(
                                    text = "目标绩点反推模拟器 ♪",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Spacer(Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    OutlinedTextField(
                                        value = targetGpaText,
                                        onValueChange = { targetGpaText = it },
                                        label = { Text("目标 GPA") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.weight(1f),
                                    )
                                    OutlinedTextField(
                                        value = remCreditsText,
                                        onValueChange = { remCreditsText = it },
                                        label = { Text("剩余学分") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                Spacer(Modifier.height(10.dp))
                                val adviceText = when (advice) {
                                    is TargetGpaAdvice.AlreadyAchieved ->
                                        "太厉害啦！目前绩点 ${String.format(Locale.US, "%.2f", advice.currentGpa)} 已经超过这个目标了，保持稳健就能稳稳拿下♪"
                                    is TargetGpaAdvice.Reachable ->
                                        "接下来这 ${String.format(Locale.US, "%.1f", remVal)} 学分，平均绩点需要达到 ${String.format(Locale.US, "%.2f", advice.requiredGpa)}（${advice.approxScoreHint}）就能达成目标哦♪"
                                    is TargetGpaAdvice.Unreachable ->
                                        "按剩余学分满绩计算，总绩点上限约 ${String.format(Locale.US, "%.2f", advice.maxPossibleGpa)}；把目标微调一下，一步步往上冲会更稳妥呢♪"
                                }
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = palette.pillPurpleBg,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = adviceText,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        color = palette.pillPurpleFg,
                                    )
                                }
                            }
                        }

                        // 4. 成绩明细列表
                        item(key = "grades_header") {
                            Text(
                                text = "已录入科目（${grades.size}）",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }

                        if (grades.isEmpty()) {
                            item(key = "grades_empty") {
                                ElysiaGlassCard {
                                    Text(
                                        text = "成绩单还是空的呢。点上方「一键从时光课表导入」或右上角「＋ 记一科」，就能开始测算这学期的 GPA 啦♪",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        } else {
                            items(grades, key = { it.id }) { item ->
                                val pt = GpaCalculator.scoreToPoint(item.score, scale)
                                val letter = GpaCalculator.letterGrade(item.score)
                                val accent = when {
                                    item.score >= 90 -> Color(0xFFEA6DA6)
                                    item.score >= 80 -> Color(0xFF9F70E6)
                                    item.score >= 60 -> Color(0xFF5FA2D8)
                                    else -> MaterialTheme.colorScheme.error
                                }
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(18.dp))
                                        .clickable {
                                            editing = item
                                            showEditor = true
                                        },
                                    shape = RoundedCornerShape(18.dp),
                                    color = palette.cardBg,
                                    border = BorderStroke(1.dp, palette.cardBorder),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = accent.copy(alpha = 0.16f),
                                        ) {
                                            Text(
                                                text = letter,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = accent,
                                            )
                                        }
                                        Column(Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                Text(
                                                    text = item.name,
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                if (item.isEstimated) {
                                                    ElysiaPillBadge(
                                                        text = "预估",
                                                        containerColor = palette.pillPurpleBg,
                                                        contentColor = palette.pillPurpleFg,
                                                    )
                                                }
                                            }
                                            Text(
                                                text = "${item.semester} · ${String.format(Locale.US, "%.1f", item.credits)} 学分 · 绩点 ${String.format(Locale.US, "%.2f", pt)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        Text(
                                            text = "${String.format(Locale.US, "%.0f", item.score)}分",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = accent,
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // Tab 1：成长周报
                    val doneDdls = ddls.count { it.done }
                    val pendingDdls = ddls.count { !it.done }
                    val budget = lifeCfg.monthlyBudgetYuan.coerceAtLeast(1.0)
                    val budgetLeft = (budget - monthExpense).coerceAtLeast(0.0)
                    val remark = buildString {
                        when {
                            studyState.streakDays >= 5 -> append("已经连续专注打卡 ${studyState.streakDays} 天了呢，这份自律比水晶还耀眼呀♪ ")
                            studyState.todayFocusMinutes >= 45 -> append("今天已经认真专注了 ${studyState.todayFocusMinutes} 分钟，节奏稳稳的真棒呢♪ ")
                            else -> append("每天前进一点点就很了不起啦，今天也挑一件事和爱莉一起开一轮专注吧♪ ")
                        }
                        if (pendingDdls > 0) {
                            append("流光日程还有 $pendingDdls 项待完成，提前收尾心里会轻松很多哦。")
                        } else {
                            append("手头的流光日程都清得干干净净，难得的清爽时刻呢。")
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        item(key = "report_hero") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(24.dp))
                                    .background(
                                        Brush.linearGradient(
                                            listOf(Color(0xFF21163A), Color(0xFF452460), Color(0xFF7B376E))
                                        )
                                    )
                                    .padding(18.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    ElysiaAvatar(size = 52.dp, ringWidth = 2.dp)
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = "✦ 爱莉的阶段成长寄语",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFFFFB5D8),
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = remark,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = Color(0xFFFFF5FA),
                                            lineHeight = 20.sp,
                                        )
                                    }
                                }
                            }
                        }

                        item(key = "report_grid_1") {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                ReportMetricCard(
                                    title = "今日专注",
                                    value = "${studyState.todayFocusMinutes} 分",
                                    sub = "连续打卡 ${studyState.streakDays} 天",
                                    accent = PinkPrimary,
                                    modifier = Modifier.weight(1f),
                                )
                                ReportMetricCard(
                                    title = "流光日程",
                                    value = "$doneDdls 已划掉",
                                    sub = "待办 $pendingDdls 项",
                                    accent = IrisPurple,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }

                        item(key = "report_grid_2") {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                ReportMetricCard(
                                    title = "爱莉抽背词库",
                                    value = "$flashcardCount 张",
                                    sub = "拍板书 / AI 笔记随时扩充",
                                    accent = Color(0xFF4F9BE0),
                                    modifier = Modifier.weight(1f),
                                )
                                ReportMetricCard(
                                    title = "本月生活费",
                                    value = "¥${String.format(Locale.CHINA, "%.0f", monthExpense)}",
                                    sub = "预算剩余 ¥${String.format(Locale.CHINA, "%.0f", budgetLeft)}",
                                    accent = Color(0xFF47AE98),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }

                        item(key = "report_gpa_card") {
                            ElysiaGlassCard {
                                Text(
                                    text = "学业绩点快照",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = if (summary.courseCount > 0) {
                                        "当前 ${scale.label} 综合绩点 ${String.format(Locale.US, "%.2f", summary.gpa)}，加权均分 ${String.format(Locale.US, "%.1f", summary.weightedAvg)}（共 ${summary.courseCount} 门课 / ${String.format(Locale.US, "%.1f", summary.totalCredits)} 学分）。"
                                    } else {
                                        "还没有录入课程成绩，切到「绩点测算」页签可一键从「时光课表」导入本学期课程哦♪"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditor) {
        CourseGradeEditorDialog(
            initial = editing,
            onDismiss = { showEditor = false },
            onDelete = editing?.let { target ->
                {
                    showEditor = false
                    scope.launch {
                        withContext(Dispatchers.IO) { db.courseGradeDao().deleteById(target.id) }
                        snackbar.showSnackbar("已删除《${target.name}》")
                    }
                }
            },
            onSave = { entity ->
                showEditor = false
                scope.launch {
                    withContext(Dispatchers.IO) {
                        if (entity.id == 0L) db.courseGradeDao().insert(entity)
                        else db.courseGradeDao().update(entity)
                    }
                    snackbar.showSnackbar("已保存《${entity.name}》成绩 ♪")
                }
            },
        )
    }
}

@Composable
private fun GrowthTabPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = if (selected) {
        Modifier.background(Brush.horizontalGradient(listOf(PinkPrimary, IrisPurple)), RoundedCornerShape(18.dp))
    } else Modifier
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .then(bg)
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ReportMetricCard(
    title: String,
    value: String,
    sub: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val palette = LocalElysiaPalette.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = palette.cardBg,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = accent,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = sub,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CourseGradeEditorDialog(
    initial: CourseGradeEntity?,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)?,
    onSave: (CourseGradeEntity) -> Unit,
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var credits by remember { mutableStateOf(initial?.credits?.toString() ?: "2.0") }
    var score by remember { mutableStateOf(initial?.score?.toInt()?.toString() ?: "88") }
    var semester by remember { mutableStateOf(initial?.semester ?: "本学期") }
    var isEstimated by remember { mutableStateOf(initial?.isEstimated ?: false) }

    val parsedCredits = credits.toDoubleOrNull()
    val parsedScore = score.toDoubleOrNull()
    val canSave = name.isNotBlank() && parsedCredits != null && parsedCredits > 0 && parsedScore != null && parsedScore in 0.0..100.0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "录入课程成绩" else "编辑课程成绩", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("课程名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = credits,
                        onValueChange = { credits = it },
                        label = { Text("学分") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = score,
                        onValueChange = { score = it },
                        label = { Text("百分制分数") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                }
                OutlinedTextField(
                    value = semester,
                    onValueChange = { semester = it },
                    label = { Text("学期标签（如 大二上）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = isEstimated, onCheckedChange = { isEstimated = it })
                    Text("标记为预估分数（出分前模拟用）", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = canSave,
                onClick = {
                    onSave(
                        (initial ?: CourseGradeEntity(name = "", credits = 2.0, score = 88.0)).copy(
                            name = name.trim(),
                            credits = parsedCredits!!,
                            score = parsedScore!!,
                            semester = semester.trim().ifBlank { "本学期" },
                            isEstimated = isEstimated,
                        )
                    )
                },
            ) { Text("保存") }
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
