package io.github.devoteeofelysia.companion.ui.memory

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.devoteeofelysia.companion.CompanionApp
import io.github.devoteeofelysia.companion.data.db.FactEntity
import io.github.devoteeofelysia.companion.data.db.SummaryEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemoryScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as CompanionApp
    val db = app.container.db
    val scope = rememberCoroutineScope()

    val facts by remember(db) { db.factDao().observeAll() }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val summaries by remember(db) { db.summaryDao().observeAll() }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val vectorCount by remember(db) { db.memoryVectorDao().observeCount() }
        .collectAsStateWithLifecycle(initialValue = 0)

    BackHandler { onBack() }

    var editing by remember { mutableStateOf<FactEntity?>(null) }
    var confirmClear by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("记忆") },
                navigationIcon = {
                    TextButton(onClick = onBack) { Text("返回") }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.primary,
                ),
            )
        },
    ) { inner ->
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .padding(inner)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item {
                SectionTitle("长期事实（${facts.size}）")
            }
            item {
                Hint("向量索引：$vectorCount 条（MVP 用全文检索，向量表暂未写入）")
            }
            if (facts.isEmpty()) {
                item { Hint("还没有抽取到事实。多聊几句，她会记住的。") }
            }
            items(facts, key = { "f${it.id}" }) { fact ->
                FactRow(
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
                HorizontalDivider(Modifier.padding(vertical = 10.dp))
                SectionTitle("窗口摘要（${summaries.size}）")
            }
            if (summaries.isEmpty()) {
                item { Hint("窗口满 60 分钟后会自动生成摘要。") }
            }
            items(summaries, key = { "s${it.id}" }) { summary ->
                SummaryRow(summary)
            }

            item {
                HorizontalDivider(Modifier.padding(vertical = 12.dp))
                if (io.github.devoteeofelysia.companion.BuildConfig.DEBUG) {
                    TextButton(onClick = {
                        scope.launch {
                            if (app.container.windowManager.forceCloseCurrent()) {
                                app.container.memoryEngine.processClosedWindows()
                            }
                        }
                    }) { Text("DEBUG：立即总结当前窗口") }
                }
                TextButton(onClick = { confirmClear = true }) {
                    Text("清空全部记忆", color = MaterialTheme.colorScheme.error)
                }
                Text(
                    text = "事实、摘要、窗口和聊天记录会一起清空；API Key 和提醒不受影响。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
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
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
    )
}

@Composable
private fun Hint(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = 6.dp),
    )
}

@Composable
private fun FactRow(
    fact: FactEntity,
    onEdit: () -> Unit,
    onExpire: () -> Unit,
    onDelete: () -> Unit,
) {
    val expired = fact.expiresAt != null && fact.expiresAt!! <= System.currentTimeMillis()
    Column(Modifier.fillMaxWidth()) {
        Text(
            text = "${fact.subject} ${fact.predicate} ${fact.objectText}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text(
                text = buildString {
                    append(fact.status)
                    if (expired) append(" · 已过期")
                    append(" · 置信度 ${(fact.confidence * 100).toInt()}%")
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onEdit) { Text("编辑") }
            TextButton(onClick = onExpire) { Text("过期") }
            TextButton(onClick = onDelete) { Text("删除") }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
    }
}

@Composable
private fun SummaryRow(summary: SummaryEntity) {
    val format = remember { SimpleDateFormat("MM-dd HH:mm", Locale.CHINA) }
    Column(Modifier.padding(vertical = 6.dp)) {
        Text(
            text = "${format.format(Date(summary.windowStart))} – ${format.format(Date(summary.windowEnd))}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.secondary,
        )
        Text(
            text = summary.summaryText,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        if (summary.emotionTone.isNotBlank()) {
            Text(
                text = "情绪：${summary.emotionTone}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline,
            )
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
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
