package io.github.devoteeofelysia.companion.ui.cost

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.devoteeofelysia.companion.CompanionApp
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

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("开销") },
                navigationIcon = { TextButton(onClick = onBack) { Text("返回") } },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.primary,
                ),
            )
        },
    ) { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "今日",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = money(daily) + " / " + money(budget),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = "本月累计 " + money(month),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            HorizontalDivider(Modifier.padding(vertical = 14.dp))

            Text(
                text = "今日分模块",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            if (modules.isEmpty()) {
                Text(
                    text = "今天还没有产生费用。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            modules.forEach { usage ->
                Row(Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = moduleLabel(usage.module),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onBackground,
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
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
            }

            HorizontalDivider(Modifier.padding(vertical = 14.dp))

            Text(
                text = "计费按 DeepSeek 官方价目表（美元/百万 token）实时折算，闲时/忙时自动区分。" +
                    "单价或汇率变化时以应用内配置为准。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline,
            )
        }
    }
}

private fun moduleLabel(module: String): String = when (module) {
    "chat" -> "聊天"
    "fact" -> "事实抽取"
    "summary" -> "窗口摘要"
    "diary" -> "情绪日记"
    "notify" -> "通知文案"
    else -> module
}

private fun money(value: Double): String =
    if (value < 0.01) "¥" + String.format(Locale.CHINA, "%.4f", value)
    else "¥" + String.format(Locale.CHINA, "%.2f", value)
