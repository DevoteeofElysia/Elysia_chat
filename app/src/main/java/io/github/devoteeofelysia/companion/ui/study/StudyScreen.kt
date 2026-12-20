package io.github.devoteeofelysia.companion.ui.study

import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material3.AlertDialog
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import io.github.devoteeofelysia.companion.campus.CampusPrefs
import io.github.devoteeofelysia.companion.campus.LifeGuardConfig
import io.github.devoteeofelysia.companion.campus.LifeGuardPrefs
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.devoteeofelysia.companion.CompanionApp
import io.github.devoteeofelysia.companion.study.StudyMonitorService
import io.github.devoteeofelysia.companion.study.StudyPhase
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
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private data class InstalledAppItem(
    val packageName: String,
    val label: String,
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StudyScreen(
    onBack: () -> Unit,
    onFeynmanReview: (String) -> Unit,
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val app = context.applicationContext as CompanionApp
    val store = app.container.studyStore
    val lifePrefs = app.container.lifeGuardPrefs
    val config by store.config.collectAsStateWithLifecycle()
    val state by store.state.collectAsStateWithLifecycle()
    val lifeCfg by lifePrefs.config.collectAsStateWithLifecycle()
    val palette = LocalElysiaPalette.current
    var showWakeDialog by remember { mutableStateOf(false) }
    var showNightDialog by remember { mutableStateOf(false) }

    var hasUsagePerm by remember { mutableStateOf(StudyMonitorService.hasUsageStatsPermission(context)) }
    var hasOverlayPerm by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var hasExactPerm by remember { mutableStateOf(io.github.devoteeofelysia.companion.exact.ExactAlarmScheduler.canScheduleExactAlarms(context)) }
    var hasBatteryIgnore by remember {
        val pm = context.getSystemService(android.os.PowerManager::class.java)
        mutableStateOf(pm?.isIgnoringBatteryOptimizations(context.packageName) == true)
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, ev ->
            if (ev == Lifecycle.Event.ON_RESUME) {
                hasUsagePerm = StudyMonitorService.hasUsageStatsPermission(context)
                hasOverlayPerm = Settings.canDrawOverlays(context)
                hasExactPerm = io.github.devoteeofelysia.companion.exact.ExactAlarmScheduler.canScheduleExactAlarms(context)
                val pm = context.getSystemService(android.os.PowerManager::class.java)
                hasBatteryIgnore = pm?.isIgnoringBatteryOptimizations(context.packageName) == true
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(1000L)
        }
    }

    var selectedTab by rememberSaveable { mutableIntStateOf(0) } // 0: 番茄专注, 1: 规则与软件
    var pickerMode by remember { mutableStateOf<String?>(null) } // "block" / "white"

    val installedApps = remember(context) {
        val pm = context.packageManager
        val launchIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        pm.queryIntentActivities(launchIntent, PackageManager.MATCH_ALL)
            .mapNotNull { ri ->
                val pkg = ri.activityInfo?.packageName ?: return@mapNotNull null
                if (pkg == context.packageName) return@mapNotNull null
                InstalledAppItem(pkg, ri.loadLabel(pm).toString())
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label }
    }
    val appLabelMap = remember(installedApps) { installedApps.associate { it.packageName to it.label } }

    val openUsageSettings: () -> Unit = {
        runCatching {
            context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure {
            Toast.makeText(context, "请在系统设置中开启「使用情况访问权限」", Toast.LENGTH_LONG).show()
        }
    }

    ElysiaBackdrop {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                ElysiaTopBar(
                    title = "乐土自习室 ♪",
                    subtitle = "和爱莉一起专注，进步都会被悄悄记下",
                    leading = {
                        ElysiaIconChip(onClick = onBack) { tint -> ElysiaIcons.Back(tint) }
                    },
                    trailing = {
                        ElysiaPillBadge(
                            text = when {
                                state.phase == StudyPhase.FOCUSING -> "● 专注中"
                                state.phase == StudyPhase.BREAK -> "课间休息"
                                state.activeBySchedule -> "● 日程监督"
                                else -> "待命中"
                            },
                            containerColor = if (state.isSupervising) palette.pillPinkBg else palette.pillPurpleBg,
                            contentColor = if (state.isSupervising) palette.pillPinkFg else palette.pillPurpleFg,
                        )
                    },
                )
            },
        ) { inner ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(inner)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // 权限引导提示卡
                if (!hasUsagePerm) {
                    ElysiaGlassCard {
                        Text(
                            text = "开启应用监控需要「使用情况访问权限」♪",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "授权后，爱莉才能在专注时段帮你拦截分心软件、统计同应用停留时长并发送仿短信提醒。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(10.dp))
                        ElysiaGradientPillButton(
                            text = "前往开启「使用情况访问」权限",
                            onClick = openUsageSettings,
                            horizontalPadding = 16.dp,
                            verticalPadding = 9.dp,
                        )
                    }
                }

                // 顶部三格打卡统计卡
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StudyStatTile("${state.todayFocusMinutes}分", "今日专注", Modifier.weight(1f))
                    StudyStatTile("${state.streakDays}天", "连续打卡", Modifier.weight(1f))
                    StudyStatTile("${state.todayInterceptCount}次", "拦下分心", Modifier.weight(1f))
                }

                // 双标签切换
                Surface(
                    modifier = Modifier.fillMaxWidth(),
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
                        StudyTabPill("番茄专注 & 复述", selectedTab == 0, { selectedTab = 0 }, Modifier.weight(1f))
                        StudyTabPill("屏蔽规则 & 日程", selectedTab == 1, { selectedTab = 1 }, Modifier.weight(1f))
                    }
                }

                if (selectedTab == 0) {
                    // 乐土自习室 2.0：深邃星海发光圆环主视觉卡
                    val rem = state.remainingSeconds(nowMs)
                    val totalSec = when (state.phase) {
                        StudyPhase.FOCUSING -> (state.plannedFocusMinutes * 60).coerceAtLeast(1)
                        StudyPhase.BREAK -> (config.breakMinutes * 60).coerceAtLeast(1)
                        StudyPhase.IDLE -> (config.focusMinutes * 60).coerceAtLeast(1)
                    }
                    val progress = if (state.phase == StudyPhase.IDLE) 1f else (rem.toFloat() / totalSec).coerceIn(0f, 1f)
                    val displaySec = if (state.phase == StudyPhase.IDLE) config.focusMinutes * 60 else rem

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(26.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(0xFF1D1432), Color(0xFF351E50), Color(0xFF5D2D6E))
                                )
                            )
                            .padding(horizontal = 18.dp, vertical = 20.dp),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(196.dp)) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val stroke = 9.5.dp.toPx()
                                    val inset = stroke / 2f
                                    val arcSize = Size(size.width - stroke, size.height - stroke)
                                    drawArc(
                                        color = Color.White.copy(alpha = 0.12f),
                                        startAngle = 0f,
                                        sweepAngle = 360f,
                                        useCenter = false,
                                        topLeft = Offset(inset, inset),
                                        size = arcSize,
                                        style = Stroke(width = stroke),
                                    )
                                    drawArc(
                                        brush = Brush.sweepGradient(
                                            listOf(Color(0xFFFF8EC4), Color(0xFFA878F5), Color(0xFFFF8EC4))
                                        ),
                                        startAngle = -90f,
                                        sweepAngle = 360f * progress,
                                        useCenter = false,
                                        topLeft = Offset(inset, inset),
                                        size = arcSize,
                                        style = Stroke(width = stroke, cap = StrokeCap.Round),
                                    )
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = "%02d:%02d".format(displaySec / 60, displaySec % 60),
                                        fontSize = 36.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFFFFF5FA),
                                    )
                                    Text(
                                        text = when (state.phase) {
                                            StudyPhase.FOCUSING -> "专注守护中 · 休息 ${config.breakMinutes} 分"
                                            StudyPhase.BREAK -> "课间休息中 · 已放行♪"
                                            StudyPhase.IDLE -> "专注 ${config.focusMinutes} 分 · 休息 ${config.breakMinutes} 分"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFFE4B7DA),
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }

                            if (state.phase == StudyPhase.IDLE) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    listOf(25 to 5, 45 to 10, 60 to 10, 90 to 15).forEach { (f, b) ->
                                        val active = config.focusMinutes == f && config.breakMinutes == b
                                        Surface(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(999.dp))
                                                .clickable {
                                                    store.updateConfig { it.copy(focusMinutes = f, breakMinutes = b) }
                                                },
                                            shape = RoundedCornerShape(999.dp),
                                            color = if (active) Color(0xFFEB72A8) else Color.White.copy(alpha = 0.12f),
                                        ) {
                                            Text(
                                                text = "$f/${b}分",
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = if (active) Color.White else Color(0xFFF3D7EE),
                                            )
                                        }
                                    }
                                }

                                ElysiaGradientPillButton(
                                    text = "开启专注 · 爱莉监督中 ♪",
                                    onClick = {
                                        if (!hasUsagePerm) {
                                            openUsageSettings()
                                            Toast.makeText(context, "请先授予「使用情况访问权限」再开启专注♪", Toast.LENGTH_SHORT).show()
                                        } else {
                                            store.startFocus(config.focusMinutes)
                                            StudyMonitorService.syncRunning(context)
                                            Toast.makeText(context, "专注开始啦！爱莉会好好监督你的哦♪", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    horizontalPadding = 28.dp,
                                    verticalPadding = 12.dp,
                                )
                            } else {
                                // 专注/休息中支持提前结束（若开了温柔反悔锁，需长按 5 秒）
                                GentleStopButton(
                                    gentleLock = config.gentleLockEnabled && state.phase == StudyPhase.FOCUSING,
                                    label = if (state.phase == StudyPhase.FOCUSING) "提前结束本轮专注" else "结束休息",
                                    onConfirmStop = {
                                        store.stopSession()
                                        StudyMonitorService.syncRunning(context)
                                        Toast.makeText(context, "已结束本轮状态♪", Toast.LENGTH_SHORT).show()
                                    },
                                )
                            }
                        }
                    }

                    // 早八叫醒 & 深夜防熬夜双守护卡
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        GuardJewelCard(
                            title = "☀ 早八叫醒",
                            timeText = "%02d:%02d".format(lifeCfg.earlyWakeHour, lifeCfg.earlyWakeMinute),
                            desc = if (lifeCfg.earlyWakeOnlyOnMorningClass) {
                                "有早课时准点响铃，关应用也必响♪"
                            } else {
                                "每天准点爱莉叫醒，点击可改时间"
                            },
                            enabled = lifeCfg.earlyWakeEnabled,
                            onToggle = { on ->
                                val next = lifePrefs.update { it.copy(earlyWakeEnabled = on) }
                                LifeGuardPrefs.scheduleAlarms(context, next)
                                Toast.makeText(
                                    context,
                                    if (on) "早八叫醒已开启（%02d:%02d）♪".format(next.earlyWakeHour, next.earlyWakeMinute)
                                    else "已关闭早八叫醒",
                                    Toast.LENGTH_SHORT,
                                ).show()
                            },
                            onClick = { showWakeDialog = true },
                            modifier = Modifier.weight(1f),
                        )
                        GuardJewelCard(
                            title = "🌙 深夜守护",
                            timeText = "%02d:%02d".format(lifeCfg.nightGuardHour, lifeCfg.nightGuardMinute),
                            desc = if (lifeCfg.nightGuardAutoBlock) {
                                "到点催睡 + 温和拦截娱乐软件"
                            } else {
                                "到点桌宠犯困提醒早点休息"
                            },
                            enabled = lifeCfg.nightGuardEnabled,
                            onToggle = { on ->
                                val next = lifePrefs.update { it.copy(nightGuardEnabled = on) }
                                LifeGuardPrefs.scheduleAlarms(context, next)
                                Toast.makeText(
                                    context,
                                    if (on) "深夜守护已开启（%02d:%02d）♪".format(next.nightGuardHour, next.nightGuardMinute)
                                    else "已关闭深夜守护",
                                    Toast.LENGTH_SHORT,
                                ).show()
                            },
                            onClick = { showNightDialog = true },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    // 课间费曼复述 + 正反馈联动说明卡
                    ElysiaGlassCard {
                        Text(
                            text = "学习正反馈 & 课间费曼复述 ♪",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "• 完成一轮专注自动奖励桌宠好感度（25分 +10♥ / 45分+ +25♥）、心情拉满并吹喇叭庆祝；\n" +
                                "• 每日专注成果自动同步进「记忆花笺」，聊天时爱莉会主动夸你哦♪",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    onFeynmanReview("爱莉，我刚刚学完了一段内容，我用自己的话复述一遍给你听，你帮我听听有没有讲漏或不清楚的地方好不好♪：")
                                },
                            shape = RoundedCornerShape(14.dp),
                            color = palette.pillPinkBg,
                            border = BorderStroke(1.dp, palette.cardBorder),
                        ) {
                            Text(
                                text = "课间复述：给爱莉讲讲刚才学了什么 ♪",
                                modifier = Modifier.padding(vertical = 11.dp, horizontal = 14.dp),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = palette.pillPinkFg,
                            )
                        }
                    }
                } else {
                    // 规则与软件管理页签
                    ElysiaGlassCard {
                        Text(
                            text = "严格禁止应用（点击立即切回爱莉）",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Spacer(Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            config.blockedPackages.forEach { pkg ->
                                AppTagPill(
                                    label = "${appLabelMap[pkg] ?: pkg} ×",
                                    isBan = true,
                                    onClick = {
                                        store.updateConfig { it.copy(blockedPackages = it.blockedPackages - pkg) }
                                    },
                                )
                            }
                            AppTagPill(
                                label = "＋ 选择禁止应用",
                                isBan = true,
                                onClick = { pickerMode = "block" },
                            )
                        }

                        Spacer(Modifier.height(14.dp))
                        HorizontalDivider(color = palette.topBarBorder)
                        Spacer(Modifier.height(12.dp))

                        Text(
                            text = "学习豁免白名单（停留再久都不打扰）",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = palette.pillTealFg,
                        )
                        Spacer(Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            AppTagPill("爱莉希雅 ✓", isBan = false, onClick = {})
                            config.whitelistPackages.forEach { pkg ->
                                AppTagPill(
                                    label = "${appLabelMap[pkg] ?: pkg} ×",
                                    isBan = false,
                                    onClick = {
                                        store.updateConfig { it.copy(whitelistPackages = it.whitelistPackages - pkg) }
                                    },
                                )
                            }
                            AppTagPill(
                                label = "＋ 添加白名单",
                                isBan = false,
                                onClick = { pickerMode = "white" },
                            )
                        }
                    }

                    // 停留超时仿短信提醒 + 定时自习日程
                    ElysiaGlassCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "单应用连续停留提醒上限",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "${config.sameAppLimitMinutes} 分钟",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = palette.pillPinkFg,
                            )
                        }
                        Text(
                            text = "非白名单应用连续停留超时，立即弹出「爱莉仿短信」高优横幅提醒",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Slider(
                            value = config.sameAppLimitMinutes.toFloat(),
                            onValueChange = { v -> store.updateConfig { it.copy(sameAppLimitMinutes = v.roundToInt()) } },
                            valueRange = 3f..60f,
                            colors = SliderDefaults.colors(thumbColor = PinkPrimary, activeTrackColor = PinkPrimary),
                        )

                        StudyToggleRow(
                            title = "提醒后再超 5 分钟自动拉回拦截",
                            subtitle = "防止刷忘我无视短信提醒",
                            checked = config.overstayAutoBlock,
                            onCheckedChange = { v -> store.updateConfig { it.copy(overstayAutoBlock = v) } },
                        )

                        HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = palette.topBarBorder)

                        StudyToggleRow(
                            title = "每日定时自习日程（%02d:%02d - %02d:%02d）".format(
                                config.scheduleStartHour, config.scheduleStartMinute,
                                config.scheduleEndHour, config.scheduleEndMinute,
                            ),
                            subtitle = "到点自动进入监督模式，无需手动开启",
                            checked = config.scheduleEnabled,
                            onCheckedChange = { v ->
                                store.updateConfig { it.copy(scheduleEnabled = v) }
                                StudyMonitorService.syncRunning(context)
                            },
                        )

                        if (config.scheduleEnabled) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("开始时刻：${config.scheduleStartHour}:00", style = MaterialTheme.typography.labelMedium)
                                Text("结束时刻：${config.scheduleEndHour}:00", style = MaterialTheme.typography.labelMedium)
                            }
                            Slider(
                                value = config.scheduleStartHour.toFloat(),
                                onValueChange = { h -> store.updateConfig { it.copy(scheduleStartHour = h.roundToInt(), scheduleStartMinute = 0) } },
                                valueRange = 6f..22f,
                                colors = SliderDefaults.colors(thumbColor = PinkPrimary, activeTrackColor = PinkPrimary),
                            )
                            Slider(
                                value = config.scheduleEndHour.toFloat(),
                                onValueChange = { h -> store.updateConfig { it.copy(scheduleEndHour = h.roundToInt(), scheduleEndMinute = 0) } },
                                valueRange = 7f..23f,
                                colors = SliderDefaults.colors(thumbColor = IrisPurple, activeTrackColor = IrisPurple),
                            )
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = palette.topBarBorder)

                        StudyToggleRow(
                            title = "温柔反悔锁（长按 5 秒防手滑退出）",
                            subtitle = "电话与系统短信始终放行，不耽误急事",
                            checked = config.gentleLockEnabled,
                            onCheckedChange = { v -> store.updateConfig { it.copy(gentleLockEnabled = v) } },
                        )
                        StudyToggleRow(
                            title = "联动桌宠静默监督 & 同步记忆花笺",
                            subtitle = "专注时安静陪伴，完成吹喇叭奖好感并记录成果",
                            checked = config.linkPetAndMemory,
                            onCheckedChange = { v -> store.updateConfig { it.copy(linkPetAndMemory = v) } },
                        )
                    }

                    // 后台长期监控保活自检卡（v1.8.0）
                    ElysiaGlassCard {
                        val readyCount = listOf(hasUsagePerm, hasOverlayPerm, hasExactPerm, hasBatteryIgnore).count { it }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "后台长期保活自检",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            ElysiaPillBadge(
                                text = if (readyCount == 4) "✦ 全部就绪 4/4" else "已就绪 $readyCount/4",
                                containerColor = if (readyCount == 4) palette.pillTealBg else palette.pillPinkBg,
                                contentColor = if (readyCount == 4) palette.pillTealFg else palette.pillPinkFg,
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "已启用 2 分钟精准心跳续活与增量事件追踪；确保下方四项全绿，切后台数小时也能稳定拦截与提醒♪",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            KeepAliveStatusChip("使用情况访问", hasUsagePerm, openUsageSettings)
                            KeepAliveStatusChip("悬浮窗拉起", hasOverlayPerm) {
                                runCatching {
                                    context.startActivity(
                                        Intent(
                                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                            android.net.Uri.parse("package:${context.packageName}"),
                                        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                            }
                            KeepAliveStatusChip("精准定时续活", hasExactPerm) {
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                                            .setData(android.net.Uri.parse("package:${context.packageName}"))
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                            }
                            KeepAliveStatusChip("电池不受限制", hasBatteryIgnore) {
                                runCatching {
                                    context.startActivity(
                                        Intent(
                                            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                            android.net.Uri.parse("package:${context.packageName}"),
                                        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }.onFailure {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pickerMode?.let { mode ->
        val isBlock = mode == "block"
        AppPickerDialog(
            title = if (isBlock) "选择专注时严格禁止的应用" else "选择学习豁免白名单应用",
            apps = installedApps,
            selected = if (isBlock) config.blockedPackages else config.whitelistPackages,
            onToggle = { pkg ->
                store.updateConfig { cur ->
                    if (isBlock) {
                        val next = if (pkg in cur.blockedPackages) cur.blockedPackages - pkg else cur.blockedPackages + pkg
                        cur.copy(blockedPackages = next, whitelistPackages = cur.whitelistPackages - pkg)
                    } else {
                        val next = if (pkg in cur.whitelistPackages) cur.whitelistPackages - pkg else cur.whitelistPackages + pkg
                        cur.copy(whitelistPackages = next, blockedPackages = cur.blockedPackages - pkg)
                    }
                }
            },
            onDismiss = { pickerMode = null },
        )
    }

    if (showWakeDialog) {
        GuardConfigDialog(
            title = "☀ 早八叫醒设置 ♪",
            initialTime = "%02d:%02d".format(lifeCfg.earlyWakeHour, lifeCfg.earlyWakeMinute),
            toggleLabel = "仅当天 09:00 前有早课时响铃",
            toggleSub = "自动联动「时光课表」判断当天有没有早课",
            initialToggle = lifeCfg.earlyWakeOnlyOnMorningClass,
            onDismiss = { showWakeDialog = false },
            onSave = { h, m, flag ->
                val next = lifePrefs.update {
                    it.copy(
                        earlyWakeEnabled = true,
                        earlyWakeHour = h,
                        earlyWakeMinute = m,
                        earlyWakeOnlyOnMorningClass = flag,
                    )
                }
                LifeGuardPrefs.scheduleAlarms(context, next)
                showWakeDialog = false
                Toast.makeText(context, "早八叫醒已设为 %02d:%02d ♪".format(h, m), Toast.LENGTH_SHORT).show()
            },
        )
    }

    if (showNightDialog) {
        GuardConfigDialog(
            title = "🌙 深夜防熬夜守护 ♪",
            initialTime = "%02d:%02d".format(lifeCfg.nightGuardHour, lifeCfg.nightGuardMinute),
            toggleLabel = "催睡后自动温和拦截娱乐软件",
            toggleSub = "到点先触发桌宠困倦提醒，并自动守护 90 分钟防止报复性熬夜",
            initialToggle = lifeCfg.nightGuardAutoBlock,
            onDismiss = { showNightDialog = false },
            onSave = { h, m, flag ->
                val next = lifePrefs.update {
                    it.copy(
                        nightGuardEnabled = true,
                        nightGuardHour = h,
                        nightGuardMinute = m,
                        nightGuardAutoBlock = flag,
                    )
                }
                LifeGuardPrefs.scheduleAlarms(context, next)
                showNightDialog = false
                Toast.makeText(context, "深夜守护已设为 %02d:%02d ♪".format(h, m), Toast.LENGTH_SHORT).show()
            },
        )
    }
}

@Composable
private fun KeepAliveStatusChip(
    label: String,
    granted: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalElysiaPalette.current
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(999.dp),
        color = if (granted) palette.pillTealBg else MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
        border = BorderStroke(
            1.dp,
            if (granted) palette.pillTealFg.copy(alpha = 0.28f) else MaterialTheme.colorScheme.error.copy(alpha = 0.35f),
        ),
    ) {
        Text(
            text = if (granted) "✓ $label" else "去开启 · $label",
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = if (granted) palette.pillTealFg else MaterialTheme.colorScheme.error,
        )
    }
}

@Composable
private fun GuardJewelCard(
    title: String,
    timeText: String,
    desc: String,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalElysiaPalette.current
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = if (palette.isDark) Color(0xFF281B3E) else palette.cardBg,
        border = BorderStroke(
            1.dp,
            if (enabled) Color(0x66EA74AC) else palette.cardBorder,
        ),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = title,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Switch(checked = enabled, onCheckedChange = onToggle)
            }
            Text(
                text = timeText,
                fontSize = 21.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (enabled) PinkPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = desc,
                fontSize = 10.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 14.sp,
            )
        }
    }
}

@Composable
private fun GuardConfigDialog(
    title: String,
    initialTime: String,
    toggleLabel: String,
    toggleSub: String,
    initialToggle: Boolean,
    onDismiss: () -> Unit,
    onSave: (hour: Int, minute: Int, flag: Boolean) -> Unit,
) {
    var timeText by remember { mutableStateOf(initialTime) }
    var flag by remember { mutableStateOf(initialToggle) }
    var err by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = timeText,
                    onValueChange = { timeText = it; err = null },
                    label = { Text("触发时间（格式 HH:mm）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(toggleLabel, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text(toggleSub, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = flag, onCheckedChange = { flag = it })
                }
                err?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val hm = CampusPrefs.parseHm(timeText)
                if (hm == null) {
                    err = "请输入正确时间，例如 07:20 或 23:30"
                    return@TextButton
                }
                onSave(hm.first, hm.second, flag)
            }) { Text("保存并开启 ♪") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

@Composable
private fun StudyStatTile(value: String, label: String, modifier: Modifier = Modifier) {
    val palette = LocalElysiaPalette.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, palette.cardBorder),
    ) {
        Column(
            modifier = Modifier
                .background(Brush.linearGradient(listOf(palette.pillPinkBg, palette.pillPurpleBg)))
                .padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun StudyTabPill(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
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
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun GentleStopButton(
    gentleLock: Boolean,
    label: String,
    onConfirmStop: () -> Unit,
) {
    val palette = LocalElysiaPalette.current
    var holding by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(holding) {
        if (!holding) {
            progress = 0f
            return@LaunchedEffect
        }
        val total = 5000L
        var elapsed = 0L
        while (holding && elapsed < total) {
            delay(50L)
            elapsed += 50L
            progress = (elapsed.toFloat() / total).coerceIn(0f, 1f)
        }
        if (holding && progress >= 1f) {
            holding = false
            onConfirmStop()
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .pointerInput(gentleLock) {
                detectTapGestures(
                    onTap = { if (!gentleLock) onConfirmStop() },
                    onPress = {
                        if (gentleLock) {
                            holding = true
                            tryAwaitRelease()
                            holding = false
                        }
                    },
                )
            },
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, palette.cardBorder),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = if (gentleLock) {
                    if (holding) "保持按住 5 秒以解除温柔反悔锁…" else "温柔反悔锁已开启 · 长按 5 秒$label"
                } else label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (progress > 0f) {
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(CircleShape),
                    color = PinkPrimary,
                )
            }
        }
    }
}

@Composable
private fun AppTagPill(label: String, isBan: Boolean, onClick: () -> Unit) {
    val palette = LocalElysiaPalette.current
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(999.dp),
        color = if (isBan) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f) else palette.pillTealBg,
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (isBan) MaterialTheme.colorScheme.error else palette.pillTealFg,
        )
    }
}

@Composable
private fun StudyToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun AppPickerDialog(
    title: String,
    apps: List<InstalledAppItem>,
    selected: Set<String>,
    onToggle: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalElysiaPalette.current
    var query by remember { mutableStateOf("") }
    val filtered = remember(apps, query) {
        if (query.isBlank()) apps
        else apps.filter { it.label.contains(query, ignoreCase = true) || it.packageName.contains(query, ignoreCase = true) }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, palette.cardBorder),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("搜索应用名称…") },
                    singleLine = true,
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    filtered.forEach { item ->
                        val checked = item.packageName in selected
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggle(item.packageName) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = checked, onCheckedChange = { onToggle(item.packageName) })
                            Spacer(Modifier.width(6.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = item.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = item.packageName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.outline,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("选好啦♪", color = palette.pillPinkFg, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
