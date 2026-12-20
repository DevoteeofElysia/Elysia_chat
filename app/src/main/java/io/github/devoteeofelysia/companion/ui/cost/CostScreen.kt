package io.github.devoteeofelysia.companion.ui.cost

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.devoteeofelysia.companion.CompanionApp
import io.github.devoteeofelysia.companion.ui.theme.ElysiaBackdrop
import io.github.devoteeofelysia.companion.ui.theme.ElysiaGlassCard
import io.github.devoteeofelysia.companion.ui.theme.ElysiaIconChip
import io.github.devoteeofelysia.companion.ui.theme.ElysiaIcons
import io.github.devoteeofelysia.companion.ui.theme.ElysiaTopBar
import io.github.devoteeofelysia.companion.ui.theme.IrisPurple
import io.github.devoteeofelysia.companion.ui.theme.PinkPrimary
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CostScreen(onBack: () -> Unit) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val app = context.applicationContext as CompanionApp
    val dao = app.container.db.usageDao()
    val today = remember { app.container.today() }
    val monthPrefix = remember(today) { today.substring(0, 7) }

    val daily by remember(today) { dao.observeDailyCost(today) }
        .collectAsStateWithLifecycle(initialValue = 0.0)
    val month by remember(monthPrefix) { dao.observeMonthCost(monthPrefix) }
        .collectAsStateWithLifecycle(initialValue = 0.0)
    val modules by remember(today) { dao.observeTodayByModule(today) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val budget by remember { app.container.settings.dailyBudgetCny }
        .collectAsStateWithLifecycle(initialValue = 3.0)

    val ratio = if (budget > 0) (daily / budget).toFloat().coerceIn(0f, 1f) else 0f

    ElysiaBackdrop {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                ElysiaTopBar(
                    title = "灵感开销",
                    subtitle = "DeepSeek 实时计价",
                    leading = {
                        ElysiaIconChip(onClick = onBack) { tint ->
                            ElysiaIcons.Back(tint)
                        }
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
                // 深莓紫-玫瑰星海主预算仪表盘
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF211638), Color(0xFF42225A), Color(0xFF703165))
                            )
                        )
                        .padding(horizontal = 18.dp, vertical = 18.dp),
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "✦ 今日灵感预算",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFFFB5D8),
                                fontWeight = FontWeight.Bold,
                            )
                            val pct = (ratio * 100).toInt()
                            Text(
                                text = "已用 $pct%",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFFFDCEB),
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = money(daily),
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFFFFF5FA),
                        )
                        Text(
                            text = "今日上限 ${money(budget)} · 本月累计 ${money(month)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFE7C7E8),
                        )
                        Spacer(Modifier.height(12.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color.White.copy(alpha = 0.16f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(ratio.coerceAtLeast(if (daily > 0) 0.03f else 0f))
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Brush.horizontalGradient(listOf(Color(0xFFFF8BC5), Color(0xFFB386F8))))
                            )
                        }
                    }
                }

                Text(
                    text = "今日分模块消耗",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )

                if (modules.isEmpty()) {
                    ElysiaGlassCard {
                        Text(
                            text = "今天还没有产生费用，和爱莉聊聊天就会实时统计哦♪",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    val totalToday = modules.sumOf { it.cost }.coerceAtLeast(0.00001)
                    ElysiaGlassCard {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            modules.forEach { usage ->
                                val share = (usage.cost / totalToday).toFloat().coerceIn(0.04f, 1f)
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                text = moduleLabel(usage.module),
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                            Text(
                                                text = "输入 ${usage.promptTokens} · 输出 ${usage.completionTokens} tokens",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.outline,
                                            )
                                        }
                                        Text(
                                            text = money(usage.cost),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(share)
                                                .fillMaxHeight()
                                                .clip(RoundedCornerShape(2.dp))
                                                .background(Brush.horizontalGradient(listOf(PinkPrimary, IrisPurple)))
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                ElysiaGlassCard {
                    Text(
                        text = "计费按 DeepSeek 官方价目表（美元/百万 token）实时折算，闲时/忙时自动区分。单价或汇率变化时以应用内配置为准。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private fun moduleLabel(module: String): String = when (module) {
    "chat" -> "聊天"
    "fact" -> "事实抽取"
    "summary" -> "窗口摘要"
    "diary" -> "情绪日记"
    "notify" -> "通知文案"
    "letter" -> "飞花信箱"
    else -> module
}

private fun money(value: Double): String =
    if (value < 0.01) "¥" + String.format(Locale.CHINA, "%.4f", value)
    else "¥" + String.format(Locale.CHINA, "%.2f", value)
