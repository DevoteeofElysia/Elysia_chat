package io.github.devoteeofelysia.companion.ui.garden

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.devoteeofelysia.companion.data.db.SpecialDayEntity
import io.github.devoteeofelysia.companion.garden.GardenLogic
import io.github.devoteeofelysia.companion.garden.SpecialDayStatus
import io.github.devoteeofelysia.companion.ui.theme.ElysiaAvatar
import io.github.devoteeofelysia.companion.ui.theme.ElysiaGlassCard
import io.github.devoteeofelysia.companion.ui.theme.ElysiaGradientPillButton
import io.github.devoteeofelysia.companion.ui.theme.ElysiaPillBadge
import io.github.devoteeofelysia.companion.ui.theme.IrisPurple
import io.github.devoteeofelysia.companion.ui.theme.LocalElysiaPalette
import io.github.devoteeofelysia.companion.ui.theme.PinkPrimary
import java.time.LocalDate
import kotlin.random.Random
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Tab 1：重要约定（相遇纪念天数 + 生日/重要考试/回家倒数，静默同步爱莉对话与精准提醒）。
 */
@Composable
internal fun SpecialDaysTabContent(
    firstMetDate: LocalDate,
    specialDays: List<SpecialDayEntity>,
    onChangeFirstMet: (LocalDate) -> Unit,
    onSaveDay: (SpecialDayEntity) -> Unit,
    onDeleteDay: (SpecialDayEntity) -> Unit,
    onToggleRemind: (SpecialDayEntity, Boolean) -> Unit,
) {
    val palette = LocalElysiaPalette.current
    val today = remember { LocalDate.now() }
    val metDays = remember(firstMetDate, today) { GardenLogic.daysSinceMet(firstMetDate, today) }
    val statuses = remember(specialDays, today) { GardenLogic.sortSpecialDays(specialDays, today) }
    val nearest = remember(statuses) { statuses.firstOrNull { !it.isPastOnce } }

    var editingDay by remember { mutableStateOf<SpecialDayEntity?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var showMetPicker by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 顶部相遇纪念星海 Hero 卡
        item(key = "met_hero") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF1F1436), Color(0xFF42215E), Color(0xFF77336B))
                        )
                    )
                    .padding(18.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            ElysiaAvatar(size = 50.dp, ringWidth = 2.dp)
                            Column {
                                Text(
                                    text = "✦ 永恒陪伴纪念",
                                    fontSize = 11.sp,
                                    color = Color(0xFFFFB7DC),
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = "相遇第 $metDays 天",
                                    fontSize = 26.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFFFFF6FB),
                                )
                            }
                        }
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { showMetPicker = true },
                            shape = RoundedCornerShape(999.dp),
                            color = Color.White.copy(alpha = 0.14f),
                        ) {
                            Text(
                                text = "始于 ${firstMetDate.year}/${firstMetDate.monthValue}/${firstMetDate.dayOfMonth} ✎",
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFFFDDF0),
                            )
                        }
                    }

                    if (nearest != null) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White.copy(alpha = 0.11f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "下一个重要约定：${nearest.entity.title}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFFFFEFF8),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = if (nearest.isToday) "就是今天 ✦" else "还有 ${nearest.daysUntil} 天",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFFFFA5D4),
                                )
                            }
                        }
                    }
                }
            }
        }

        // 添加按钮行
        item(key = "add_special_row") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "✦ 记在心上的日子（${statuses.size}）",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = palette.subtitleColor,
                    )
                    Text(
                        text = "临近时爱莉会在聊天里悄悄记起，当天 08:30 送上祝福♪",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(8.dp))
                ElysiaGradientPillButton(
                    text = "＋ 记一个",
                    onClick = {
                        editingDay = null
                        showEditor = true
                    },
                    horizontalPadding = 12.dp,
                    verticalPadding = 7.dp,
                )
            }
        }

        items(statuses, key = { it.entity.id }) { status ->
            SpecialDayCard(
                status = status,
                onClick = {
                    editingDay = status.entity
                    showEditor = true
                },
                onToggleRemind = { enabled -> onToggleRemind(status.entity, enabled) },
            )
        }
    }

    if (showMetPicker) {
        var input by remember { mutableStateOf(firstMetDate.toString()) }
        var err by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showMetPicker = false },
            title = { Text("设置与爱莉的相遇日 ♪", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "输入你与爱莉希雅最初相遇的日期（格式 yyyy-MM-dd）：",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it; err = null },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    err?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val d = runCatching { LocalDate.parse(input.trim()) }.getOrNull()
                    when {
                        d == null -> err = "请输入 yyyy-MM-dd，例如 2026-09-01"
                        d.isAfter(today) -> err = "相遇日不能晚于今天哦"
                        else -> {
                            showMetPicker = false
                            onChangeFirstMet(d)
                        }
                    }
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { showMetPicker = false }) { Text("取消") } },
        )
    }

    if (showEditor) {
        SpecialDayEditorDialog(
            initial = editingDay,
            onDismiss = { showEditor = false },
            onDelete = editingDay?.takeIf { !it.isBuiltin }?.let { target ->
                {
                    showEditor = false
                    onDeleteDay(target)
                }
            },
            onSave = { entity ->
                showEditor = false
                onSaveDay(entity)
            },
        )
    }
}

@Composable
private fun SpecialDayCard(
    status: SpecialDayStatus,
    onClick: () -> Unit,
    onToggleRemind: (Boolean) -> Unit,
) {
    val palette = LocalElysiaPalette.current
    val accent = when {
        status.isToday -> Color(0xFFEA5B98)
        status.isPastOnce -> MaterialTheme.colorScheme.outline
        status.daysUntil <= 7 -> Color(0xFFE86EA5)
        else -> IrisPurple
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = palette.cardBg,
        border = BorderStroke(if (status.isToday) 1.5.dp else 1.dp, accent.copy(alpha = 0.32f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = accent.copy(alpha = if (palette.isDark) 0.24f else 0.13f),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = when {
                            status.isToday -> "今天"
                            status.isPastOnce -> "已过"
                            else -> "${status.daysUntil}"
                        },
                        fontSize = if (status.isToday || status.isPastOnce) 14.sp else 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (palette.isDark) Color(0xFFFFDDF0) else accent,
                    )
                    Text(
                        text = when {
                            status.isToday -> "✦ 快乐"
                            status.isPastOnce -> "${-status.daysUntil}天"
                            else -> "天后"
                        },
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "${status.entity.iconTag} ${status.entity.title}",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (status.entity.repeatYearly) {
                        ElysiaPillBadge(
                            text = status.upcomingYears?.let { "第${it}年" } ?: "每年",
                            containerColor = palette.pillPinkBg,
                            contentColor = palette.pillPinkFg,
                        )
                    }
                }
                Text(
                    text = "${status.targetDate.year}年${status.targetDate.monthValue}月${status.targetDate.dayOfMonth}日" +
                        if (status.entity.note.isNotBlank()) " · ${status.entity.note}" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Switch(
                checked = status.entity.remindEnabled,
                onCheckedChange = onToggleRemind,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpecialDayEditorDialog(
    initial: SpecialDayEntity?,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)?,
    onSave: (SpecialDayEntity) -> Unit,
) {
    val today = remember { LocalDate.now() }
    var title by remember { mutableStateOf(initial?.title ?: "") }
    var dateIso by remember { mutableStateOf(initial?.dateIso ?: today.plusDays(30).toString()) }
    var repeatYearly by remember { mutableStateOf(initial?.repeatYearly ?: false) }
    var iconTag by remember { mutableStateOf(initial?.iconTag ?: "✿") }
    var note by remember { mutableStateOf(initial?.note ?: "") }
    var err by remember { mutableStateOf<String?>(null) }
    val palette = LocalElysiaPalette.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "记下重要约定 ♪" else "编辑约定", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                if (initial == null) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf(
                            Triple("我的生日", true, "🎂"),
                            Triple("期末考试", false, "🎓"),
                            Triple("四六级考试", false, "✦"),
                            Triple("放假回家", false, "🏠"),
                        ).forEach { (preset, yearly, icon) ->
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable {
                                        title = preset
                                        repeatYearly = yearly
                                        iconTag = icon
                                    },
                                shape = RoundedCornerShape(999.dp),
                                color = palette.pillPurpleBg,
                            ) {
                                Text(
                                    text = "$icon $preset",
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.pillPurpleFg,
                                )
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("徽章", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    listOf("✿", "🎂", "✦", "🎓", "🏠", "♫").forEach { ic ->
                        val active = iconTag == ic
                        Surface(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .clickable { iconTag = ic },
                            shape = CircleShape,
                            color = if (active) PinkPrimary else palette.capsuleBg,
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(ic, fontSize = 14.sp, color = if (active) Color.White else MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; err = null },
                    label = { Text("日子名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = dateIso,
                    onValueChange = { dateIso = it; err = null },
                    label = { Text("日期（格式 yyyy-MM-dd）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("每年这一天循环纪念（生日/周年）", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = repeatYearly, onCheckedChange = { repeatYearly = it })
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(60) },
                    label = { Text("想留给那一天的备注（选填）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                err?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val t = title.trim()
                val d = runCatching { LocalDate.parse(dateIso.trim()) }.getOrNull()
                when {
                    t.isEmpty() -> err = "给这个日子起个名字吧"
                    d == null -> err = "日期格式需要是 yyyy-MM-dd，例如 2027-06-15"
                    else -> onSave(
                        (initial ?: SpecialDayEntity(title = t, dateIso = d.toString())).copy(
                            title = t,
                            dateIso = d.toString(),
                            repeatYearly = repeatYearly,
                            iconTag = iconTag,
                            note = note.trim(),
                        )
                    )
                }
            }) { Text("保存 ♪") }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) { Text("删除", color = MaterialTheme.colorScheme.error) }
                }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        },
    )
}

/**
 * Tab 2：花瓣帮选（水晶花瓣旋转帮选日常纠结）+ 微风静伴 4-4-6 呼吸放松。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DecisionAndCalmTabContent(
    calmCount: Int,
    onSendDecisionToChat: (topic: String, picked: String) -> Unit,
    onCalmCompleted: () -> Unit,
) {
    val palette = LocalElysiaPalette.current
    val scope = rememberCoroutineScope()

    var activePresetIdx by remember { mutableIntStateOf(0) }
    val activePreset = GardenLogic.DECISION_PRESETS[activePresetIdx]
    val options = remember { mutableStateListOf<String>().apply { addAll(activePreset.options) } }
    var newOptText by remember { mutableStateOf("") }
    var pickedOption by remember { mutableStateOf<String?>(null) }
    var remarkText by remember { mutableStateOf<String?>(null) }
    var spinning by remember { mutableStateOf(false) }
    val wheelRotation = remember { Animatable(0f) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 1. 水晶花瓣帮选卡
        item(key = "petal_wheel") {
            ElysiaGlassCard {
                Text(
                    text = "✿ 纠结交给爱莉 · 水晶花瓣帮选 ♪",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "不知道吃什么、先学哪科或者去哪自习？抛一枚水晶花瓣让爱莉帮你拍板吧。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))

                // 快捷场景预设切换
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    GardenLogic.DECISION_PRESETS.forEachIndexed { idx, preset ->
                        val sel = idx == activePresetIdx
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable(enabled = !spinning) {
                                    activePresetIdx = idx
                                    options.clear()
                                    options.addAll(preset.options)
                                    pickedOption = null
                                    remarkText = null
                                },
                            shape = RoundedCornerShape(999.dp),
                            color = if (sel) PinkPrimary else palette.pillPurpleBg,
                        ) {
                            Text(
                                text = preset.label,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (sel) Color.White else palette.pillPurpleFg,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                // 中央旋转水晶花瓣轮盘 + 点击抛花瓣
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(166.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    val rot = wheelRotation.value
                    Canvas(modifier = Modifier.size(152.dp)) {
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val r = size.minDimension * 0.44f
                        val petalColors = listOf(
                            Color(0xD9F484B8),
                            Color(0xCCB786F5),
                            Color(0xCCF7A6CC),
                            Color(0xCCA4C9F9),
                            Color(0xD9EC6FA8),
                            Color(0xCCC498F7),
                        )
                        for (i in 0 until 6) {
                            rotate(degrees = rot + i * 60f, pivot = center) {
                                val path = Path().apply {
                                    moveTo(center.x, center.y)
                                    cubicTo(
                                        center.x - r * 0.44f, center.y - r * 0.42f,
                                        center.x - r * 0.24f, center.y - r * 0.96f,
                                        center.x, center.y - r,
                                    )
                                    cubicTo(
                                        center.x + r * 0.24f, center.y - r * 0.96f,
                                        center.x + r * 0.44f, center.y - r * 0.42f,
                                        center.x, center.y,
                                    )
                                    close()
                                }
                                drawPath(path = path, color = petalColors[i % petalColors.size])
                            }
                        }
                    }

                    // 中心宝石按钮
                    Surface(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .clickable(enabled = !spinning && options.isNotEmpty()) {
                                spinning = true
                                val idx = Random.nextInt(options.size)
                                val chosen = options[idx]
                                val target = wheelRotation.value + 1080f + idx * 60f + Random.nextInt(15, 45)
                                scope.launch {
                                    wheelRotation.animateTo(
                                        targetValue = target,
                                        animationSpec = tween(durationMillis = 1250, easing = FastOutSlowInEasing),
                                    )
                                    pickedOption = chosen
                                    remarkText = GardenLogic.formatElysiaPickRemark(chosen, Random.nextInt())
                                    spinning = false
                                }
                            },
                        shape = CircleShape,
                        color = Color(0xFF28173F),
                        border = BorderStroke(2.dp, Color(0xFFFFB5DC)),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = if (spinning) "…" else "抛花瓣\n♪",
                                textAlign = TextAlign.Center,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFFFFF5FA),
                                lineHeight = 15.sp,
                            )
                        }
                    }
                }

                // 揭晓结果气泡
                val res = pickedOption
                val rem = remarkText
                if (res != null && rem != null) {
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = if (palette.isDark) Color(0xFF331F49) else Color(0xFFFFF2F8),
                        border = BorderStroke(1.dp, PinkPrimary.copy(alpha = 0.45f)),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "✦ 爱莉为你选中：$res",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = PinkPrimary,
                            )
                            Text(
                                text = rem,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                lineHeight = 19.sp,
                            )
                            Text(
                                text = "把结果告诉爱莉 →",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.pillPinkFg,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onSendDecisionToChat(activePreset.label, res) }
                                    .padding(vertical = 2.dp),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Text(
                    text = "候选项（点 × 移除，随时自定义）",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    options.forEachIndexed { idx, opt ->
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable(enabled = !spinning && options.size > 1) {
                                    options.removeAt(idx)
                                },
                            shape = RoundedCornerShape(999.dp),
                            color = palette.capsuleBg,
                            border = BorderStroke(1.dp, palette.capsuleBorder),
                        ) {
                            Text(
                                text = if (options.size > 1) "$opt ×" else opt,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = newOptText,
                        onValueChange = { newOptText = it.take(18) },
                        placeholder = { Text("添一个候选项…", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    ElysiaGradientPillButton(
                        text = "添加",
                        onClick = {
                            val v = newOptText.trim()
                            if (v.isNotEmpty() && v !in options) {
                                options.add(v)
                                newOptText = ""
                            }
                        },
                        horizontalPadding = 14.dp,
                        verticalPadding = 10.dp,
                    )
                }
            }
        }

        // 2. 「和爱莉静静待一会儿」4-4-6 微风静伴呼吸卡
        item(key = "breeze_breathing") {
            BreezeBreathingCard(
                calmCount = calmCount,
                onCompleted = onCalmCompleted,
            )
        }
    }
}

@Composable
private fun BreezeBreathingCard(
    calmCount: Int,
    onCompleted: () -> Unit,
) {
    var running by remember { mutableStateOf(false) }
    var phaseLabel by remember { mutableStateOf("准备好了就轻触开始") }
    var whisper by remember { mutableStateOf("考前紧张或夜里心烦时，不用勉强自己马上振作，先和爱莉一起静静缓三口气就好。") }
    var cycleIdx by remember { mutableIntStateOf(0) }
    val ringScale = remember { Animatable(0.45f) }

    LaunchedEffect(running) {
        if (!running) {
            ringScale.snapTo(0.45f)
            if (cycleIdx in 1..3 && !phaseLabel.startsWith("已完成")) {
                phaseLabel = "已暂停 · 随时可以继续"
                whisper = "不用勉强跟着节奏走，想继续的时候再点一下就好，我一直都在这里。"
            }
            return@LaunchedEffect
        }
        val whispers = listOf(
            "慢慢吸气……把晚风和柔和的花香都吸进心里。",
            "轻轻停住四秒……感受此刻安静下来的心跳。",
            "缓缓把压力和紧绷一点点呼出去，我就在你身边。",
        )
        for (cycle in 1..3) {
            cycleIdx = cycle
            // 吸气 4 秒
            phaseLabel = "第 $cycle/3 轮 · 慢慢吸气（4秒）"
            whisper = whispers[0]
            ringScale.animateTo(1.0f, animationSpec = tween(4000, easing = LinearEasing))
            // 屏息 4 秒
            phaseLabel = "第 $cycle/3 轮 · 轻轻停住（4秒）"
            whisper = whispers[1]
            delay(4000L)
            // 慢呼 6 秒
            phaseLabel = "第 $cycle/3 轮 · 缓缓呼气（6秒）"
            whisper = whispers[2]
            ringScale.animateTo(0.42f, animationSpec = tween(6000, easing = LinearEasing))
        }
        running = false
        phaseLabel = "已完成 3 轮微风呼吸 ♪"
        whisper = "肩膀是不是松了一点呀？不管接下来要面对什么，你都已经比刚才更从容了呢。"
        onCompleted()
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF1D1535), Color(0xFF332054), Color(0xFF562E68))
                )
            )
            .padding(18.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "✦ 和爱莉静静待一会儿",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFFFFF5FA),
                )
                if (calmCount > 0) {
                    Text(
                        text = "已静伴 $calmCount 次",
                        fontSize = 11.sp,
                        color = Color(0xFFE4BFE6),
                    )
                }
            }

            Box(
                modifier = Modifier.size(134.dp),
                contentAlignment = Alignment.Center,
            ) {
                val s = ringScale.value
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val maxR = size.minDimension * 0.48f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0x66FF95CA), Color(0x28AE7DF5), Color.Transparent),
                            center = center,
                            radius = maxR * s,
                        ),
                        radius = maxR * s,
                        center = center,
                    )
                    drawCircle(
                        color = Color(0x99FFC2E2),
                        radius = maxR * s * 0.72f,
                        center = center,
                    )
                }
                Text(
                    text = if (running) "${cycleIdx}/3" else "✿",
                    fontSize = if (running) 18.sp else 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF2B1438),
                )
            }

            Text(
                text = phaseLabel,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFFFC1E1),
            )
            Text(
                text = whisper,
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFEAD4EE),
                textAlign = TextAlign.Center,
                lineHeight = 18.sp,
            )
            ElysiaGradientPillButton(
                text = if (running) "暂停静伴" else "开始 4-4-6 微风呼吸 ♪",
                onClick = { running = !running },
                horizontalPadding = 20.dp,
                verticalPadding = 9.dp,
            )
        }
    }
}
