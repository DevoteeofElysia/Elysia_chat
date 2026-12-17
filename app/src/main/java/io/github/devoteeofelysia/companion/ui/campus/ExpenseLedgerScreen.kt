package io.github.devoteeofelysia.companion.ui.campus

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.devoteeofelysia.companion.CompanionApp
import io.github.devoteeofelysia.companion.campus.ExpenseParser
import io.github.devoteeofelysia.companion.data.db.ExpenseEntity
import io.github.devoteeofelysia.companion.ui.theme.ElysiaBackdrop
import io.github.devoteeofelysia.companion.ui.theme.LocalElysiaPalette
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 流光账本（聊天式极简记账总览）：
 * - 顶部月度余粮小票主卡（本月已花 / 月预算 / 剩余日均余粮）；
 * - 聊天里顺口提到花销自动入账，也支持随时手动记一笔或调整月预算。
 */
@Composable
fun ExpenseLedgerScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val app = context.applicationContext as CompanionApp
    val dao = app.container.db.expenseDao()
    val lifePrefs = app.container.lifeGuardPrefs
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val palette = LocalElysiaPalette.current

    val monthKey = remember { YearMonth.now().toString() }
    val records by dao.observeByMonth(monthKey).collectAsStateWithLifecycle(initialValue = emptyList())
    val monthTotal by dao.observeMonthTotal(monthKey).collectAsStateWithLifecycle(initialValue = 0.0)
    val lifeCfg by lifePrefs.config.collectAsStateWithLifecycle()

    var showAdd by remember { mutableStateOf(false) }
    var showBudget by remember { mutableStateOf(false) }

    val dailyAllowance = lifeCfg.remainingDailyAllowance(monthTotal)
    val ratio = (monthTotal / lifeCfg.monthlyBudgetYuan.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f)
    val over85 = ratio >= 0.85f

    ElysiaBackdrop {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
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
                            modifier = Modifier.size(34.dp).clip(CircleShape).clickable(onClick = onBack),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("←", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = palette.iconChipTint)
                        }
                        Spacer(Modifier.width(4.dp))
                        Column {
                            Text(
                                text = "流光账本 ♪",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Text(
                                text = "$monthKey · 聊天顺口一说即可自动入账",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.subtitleColor,
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable { showBudget = true },
                            shape = RoundedCornerShape(999.dp),
                            color = palette.pillPurpleBg,
                        ) {
                            Text(
                                text = "设预算",
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.pillPurpleFg,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(listOf(Color(0xFFEB72A8), Color(0xFFB57AE6))))
                                .clickable { showAdd = true },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("+", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            },
        ) { inner ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(inner)
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // 顶部月度余粮小票卡
                item(key = "summary") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        color = if (palette.isDark) Color(0xFF281B3E) else Color(0xFFFFFDF9),
                        border = BorderStroke(1.2.dp, Color(0x5CE676A8)),
                        shadowElevation = 6.dp,
                    ) {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        Brush.horizontalGradient(
                                            if (palette.isDark) listOf(Color(0xFF472349), Color(0xFF342252))
                                            else listOf(Color(0x70FFDEEE), Color(0x66E2D6FC))
                                        )
                                    )
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "✿ ${LocalDate.now().monthValue}月生活费小票",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (palette.isDark) Color(0xFFFFCFE4) else Color(0xFF7B2B65),
                                )
                                Text(
                                    text = if (over85) "⚠ 余粮偏紧" else "✦ 节奏稳健",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (over85) Color(0xFFD9406A) else Color(0xFF1F8765),
                                )
                            }
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Bottom,
                                ) {
                                    Column {
                                        Text("本月已花", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            text = "¥%.1f".format(monthTotal),
                                            fontSize = 28.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (over85) Color(0xFFD9406A) else MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text("剩余日均余粮", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            text = "¥%.1f / 天".format(dailyAllowance),
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color(0xFF208A68),
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(99.dp))
                                        .background(Color(0x28D496C0)),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(ratio.coerceAtLeast(0.02f))
                                            .height(8.dp)
                                            .clip(RoundedCornerShape(99.dp))
                                            .background(
                                                Brush.horizontalGradient(
                                                    if (over85) listOf(Color(0xFFEC5A7E), Color(0xFFC93458))
                                                    else listOf(Color(0xFFEA70A7), Color(0xFFAD76E6))
                                                )
                                            ),
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "月度预算 ¥%.0f".format(lifeCfg.monthlyBudgetYuan),
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = "剩余 ¥%.1f".format((lifeCfg.monthlyBudgetYuan - monthTotal).coerceAtLeast(0.0)),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = palette.subtitleColor,
                                    )
                                }
                            }
                        }
                    }
                }

                if (records.isEmpty()) {
                    item(key = "empty") {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            color = palette.cardBg,
                            border = BorderStroke(1.dp, palette.cardBorder),
                        ) {
                            Column(
                                modifier = Modifier.padding(22.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text("本月还没有消费记录哦 ♪", fontWeight = FontWeight.Bold)
                                Text(
                                    "在聊天里随口跟爱莉说一句「食堂吃饭花了 18 块」，或者点右上角「+」手动记一笔吧。",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                } else {
                    items(records, key = { it.id }) { item ->
                        val zdt = Instant.ofEpochMilli(item.createdAt).atZone(ZoneId.systemDefault())
                        val ts = "%02d/%02d %02d:%02d".format(zdt.monthValue, zdt.dayOfMonth, zdt.hour, zdt.minute)
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = palette.cardBg,
                            border = BorderStroke(1.dp, palette.cardBorder),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text(ExpenseParser.categoryIcon(item.category), fontSize = 19.sp)
                                    Column {
                                        Text(item.note, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                                        Text("${item.category} · $ts", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "−¥%.1f".format(item.amount),
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFFC6336B),
                                    )
                                    TextButton(onClick = {
                                        scope.launch {
                                            withContext(Dispatchers.IO) { dao.deleteById(item.id) }
                                            snackbar.showSnackbar("已删掉这笔记录")
                                        }
                                    }) {
                                        Text("删", fontSize = 11.sp, color = MaterialTheme.colorScheme.outline)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAdd) {
        var amountStr by remember { mutableStateOf("") }
        var note by remember { mutableStateOf("") }
        var category by remember { mutableStateOf("餐饮") }
        val cats = listOf("餐饮", "饮品", "出行", "学习", "日用", "娱乐", "其他")
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("随手记一笔 ♪", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = amountStr,
                        onValueChange = { amountStr = it },
                        label = { Text("金额（元）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("备注（如：食堂晚饭）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        cats.take(4).forEach { c ->
                            CategoryChip(c, category == c) { category = c }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        cats.drop(4).forEach { c ->
                            CategoryChip(c, category == c) { category = c }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val amt = amountStr.trim().toDoubleOrNull()
                    if (amt != null && amt > 0.0) {
                        showAdd = false
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                dao.insert(
                                    ExpenseEntity(
                                        amount = amt,
                                        category = category,
                                        note = note.trim().ifBlank { "${category}消费" },
                                        monthKey = monthKey,
                                    )
                                )
                            }
                        }
                    }
                }) { Text("记好了 ♪") }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("取消") } },
        )
    }

    if (showBudget) {
        var budgetText by remember { mutableStateOf(lifeCfg.monthlyBudgetYuan.toInt().toString()) }
        AlertDialog(
            onDismissRequest = { showBudget = false },
            title = { Text("设置月度生活费预算 ♪", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = budgetText,
                    onValueChange = { budgetText = it },
                    label = { Text("每月预算（元）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val v = budgetText.trim().toDoubleOrNull()
                    if (v != null && v >= 100.0) {
                        lifePrefs.update { it.copy(monthlyBudgetYuan = v) }
                        showBudget = false
                    }
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { showBudget = false }) { Text("取消") } },
        )
    }
}

@Composable
private fun CategoryChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable(onClick = onClick),
        shape = RoundedCornerShape(999.dp),
        color = if (selected) Color(0xFFEB72A8) else Color(0x22B57AE6),
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
        )
    }
}
