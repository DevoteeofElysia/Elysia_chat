package io.github.devoteeofelysia.companion.ui.memory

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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.devoteeofelysia.companion.BuildConfig
import io.github.devoteeofelysia.companion.CompanionApp
import io.github.devoteeofelysia.companion.data.db.FactEntity
import io.github.devoteeofelysia.companion.data.db.SummaryEntity
import io.github.devoteeofelysia.companion.ui.theme.ElysiaBackdrop
import io.github.devoteeofelysia.companion.ui.theme.ElysiaGlassCard
import io.github.devoteeofelysia.companion.ui.theme.ElysiaIconChip
import io.github.devoteeofelysia.companion.ui.theme.ElysiaIcons
import io.github.devoteeofelysia.companion.ui.theme.ElysiaPillBadge
import io.github.devoteeofelysia.companion.ui.theme.ElysiaTopBar
import io.github.devoteeofelysia.companion.ui.theme.IrisPurple
import io.github.devoteeofelysia.companion.ui.theme.LocalElysiaPalette
import io.github.devoteeofelysia.companion.ui.theme.PinkPrimary
import io.github.devoteeofelysia.companion.ui.theme.TealRibbon
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemoryScreen(onBack: () -> Unit) {
    BackHandler { onBack() }

    ElysiaBackdrop {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                ElysiaTopBar(
                    title = "记忆晶簇",
                    subtitle = "她悄悄记下的点滴",
                    leading = {
                        ElysiaIconChip(onClick = onBack) { tint ->
                            ElysiaIcons.Back(tint)
                        }
                    },
                )
            },
        ) { inner ->
            MemoryTabContent(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(inner),
            )
        }
    }
}

@Composable
fun MemoryTabContent(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val app = context.applicationContext as CompanionApp
    val db = app.container.db
    val scope = rememberCoroutineScope()
    val palette = LocalElysiaPalette.current

    val facts by remember(db) { db.factDao().observeAll() }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val summaries by remember(db) { db.summaryDao().observeAll() }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val vectorCount by remember(db) { db.memoryVectorDao().observeCount() }
        .collectAsStateWithLifecycle(initialValue = 0)

    var editing by remember { mutableStateOf<FactEntity?>(null) }
    var confirmClear by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = Color.Transparent,
                        border = BorderStroke(1.dp, palette.cardBorder),
                    ) {
                        Row(
                            modifier = Modifier
                                .background(
                                    Brush.linearGradient(
                                        listOf(palette.pillPinkBg, palette.pillPurpleBg)
                                    )
                                )
                                .padding(horizontal = 16.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = "长期事实 ${facts.size} · 窗口摘要 ${summaries.size}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "全文检索 + 时间衰减 · 向量索引 $vectorCount 条",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            ElysiaIcons.Crystal(tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }

                item {
                    SectionTitle("长期事实")
                }

                if (facts.isEmpty()) {
                    item {
                        ElysiaGlassCard {
                            Text(
                                text = "还没有抽取到事实。多聊几句，她会记住的♪",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                items(facts, key = { "f${it.id}" }) { fact ->
                    FactCard(
                        fact = fact,
                        onEdit = { editing = fact },
                        onExpire = {
                            scope.launch {
                                db.factDao().update(fact.copy(expiresAt = System.currentTimeMillis()))
                            }
                        },
                        onDelete = {
                            scope.launch { db.factDao().deleteById(fact.id) }
                        },
                    )
                }

                item {
                    SectionTitle("窗口摘要")
                }

                if (summaries.isEmpty()) {
                    item {
                        ElysiaGlassCard {
                            Text(
                                text = "窗口满 60 分钟后会自动生成摘要。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                items(summaries, key = { "s${it.id}" }) { summary ->
                    SummaryCard(summary)
                }

                item {
                    Spacer(Modifier.height(4.dp))
                    if (BuildConfig.DEBUG) {
                        TextButton(onClick = {
                            scope.launch {
                                if (app.container.windowManager.forceCloseCurrent()) {
                                    app.container.memoryEngine.processClosedWindows()
                                }
                            }
                        }) { Text("DEBUG：立即总结当前窗口") }
                    }

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { confirmClear = true },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.08f),
                    ) {
                        Text(
                            text = "清空全部记忆（含事实、摘要与聊天记录）",
                            modifier = Modifier.padding(vertical = 12.dp, horizontal = 14.dp),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "API Key 和自定义提醒不受影响。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline,
                    )
                    Spacer(Modifier.height(14.dp))
                }
            }

    editing?.let { fact ->
        EditFactDialog(
            fact = fact,
            onDismiss = { editing = null },
            onSave = { subject, predicate, obj ->
                scope.launch {
                    db.factDao().update(
                        fact.copy(
                            subject = subject,
                            predicate = predicate,
                            objectText = obj,
                            lastConfirmedAt = System.currentTimeMillis(),
                        )
                    )
                }
                editing = null
            },
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("清空全部记忆？") },
            text = { Text("事实、摘要、窗口和聊天记录都会被删除，无法恢复。") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        db.factDao().clear()
                        db.summaryDao().clear()
                        db.summaryWindowDao().clear()
                        db.chatDao().clear()
                    }
                    confirmClear = false
                }) { Text("清空", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 4.dp),
    )
}

@Composable
private fun FactCard(
    fact: FactEntity,
    onEdit: () -> Unit,
    onExpire: () -> Unit,
    onDelete: () -> Unit,
) {
    val palette = LocalElysiaPalette.current
    val expiresAt = fact.expiresAt
    val expired = expiresAt != null && expiresAt <= System.currentTimeMillis()
    val confidencePct = (fact.confidence * 100).toInt().coerceIn(0, 100)
    val badgeBg = if (expired) palette.pillPurpleBg else palette.pillPinkBg
    val badgeFg = if (expired) palette.pillPurpleFg else palette.pillPinkFg

    ElysiaGlassCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            ElysiaPillBadge(
                text = buildString {
                    append(fact.status)
                    if (expired) append(" · 已过期")
                    append(" · $confidencePct%")
                },
                containerColor = badgeBg,
                contentColor = badgeFg,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "编辑",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable(onClick = onEdit),
                )
                Text(
                    text = "过期",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.clickable(onClick = onExpire),
                )
                Text(
                    text = "删除",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.clickable(onClick = onDelete),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = "${fact.subject} ${fact.predicate} ${fact.objectText}",
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(confidencePct / 100f)
                    .fillMaxHeight()
                    .background(
                        Brush.horizontalGradient(
                            if (expired) listOf(TealRibbon, IrisPurple) else listOf(PinkPrimary, IrisPurple)
                        )
                    )
            )
        }
    }
}

@Composable
private fun SummaryCard(summary: SummaryEntity) {
    val palette = LocalElysiaPalette.current
    val format = remember { SimpleDateFormat("MM-dd HH:mm", Locale.CHINA) }

    ElysiaGlassCard(accentColor = PinkPrimary) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "${format.format(Date(summary.windowStart))} – ${format.format(Date(summary.windowEnd))}",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = palette.subtitleColor,
            )
            if (summary.emotionTone.isNotBlank()) {
                ElysiaPillBadge(
                    text = summary.emotionTone,
                    containerColor = palette.pillPinkBg,
                    contentColor = palette.pillPinkFg,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = summary.summaryText,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun EditFactDialog(
    fact: FactEntity,
    onDismiss: () -> Unit,
    onSave: (String, String, String) -> Unit,
) {
    var subject by remember { mutableStateOf(fact.subject) }
    var predicate by remember { mutableStateOf(fact.predicate) }
    var obj by remember { mutableStateOf(fact.objectText) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("编辑事实") },
        text = {
            Column {
                OutlinedTextField(
                    value = subject,
                    onValueChange = { subject = it },
                    label = { Text("主体") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = predicate,
                    onValueChange = { predicate = it },
                    label = { Text("关系") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                )
                OutlinedTextField(
                    value = obj,
                    onValueChange = { obj = it },
                    label = { Text("内容") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(subject.trim(), predicate.trim(), obj.trim()) },
                enabled = subject.isNotBlank() && predicate.isNotBlank() && obj.isNotBlank(),
            ) { Text("保存") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}
