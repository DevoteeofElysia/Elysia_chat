package io.github.devoteeofelysia.companion.ui.diary

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.devoteeofelysia.companion.CompanionApp
import io.github.devoteeofelysia.companion.data.db.EmotionDiaryEntity
import java.time.LocalDate
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiaryScreen(onBack: () -> Unit) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val app = context.applicationContext as CompanionApp
    val dao = app.container.db.emotionDiaryDao()
    val scope = rememberCoroutineScope()

    val entries by remember { dao.observeAll() }
        .collectAsStateWithLifecycle(initialValue = emptyList())

    var query by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<EmotionDiaryEntity?>(null) }
    var creating by remember { mutableStateOf(false) }

    val filtered = remember(entries, query) {
        if (query.isBlank()) entries
        else entries.filter {
            it.note.contains(query, ignoreCase = true) || it.moodLabel.contains(query, ignoreCase = true)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("情绪日记") },
                navigationIcon = { TextButton(onClick = onBack) { Text("返回") } },
                actions = {
                    TextButton(onClick = { creating = true }) { Text("写一篇") }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.primary,
                    actionIconContentColor = MaterialTheme.colorScheme.primary,
                ),
            )
        },
    ) { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                placeholder = { Text("搜索日记…") },
                singleLine = true,
            )

            if (filtered.isEmpty()) {
                Text(
                    text = if (query.isBlank()) {
                        "还没有日记。每天有窗口摘要后会自动生成一条；也可以点右上角自己写。"
                    } else {
                        "没搜到。"
                    },
                    modifier = Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                LazyColumn(
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        start = 16.dp, end = 16.dp, bottom = 24.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(filtered, key = { it.id }) { entry ->
                        DiaryCard(entry = entry, onClick = { editing = entry })
                    }
                }
            }
        }
    }

    val editTarget = editing
    if (editTarget != null) {
        EditDiaryDialog(
            entry = editTarget,
            onDismiss = { editing = null },
            onSave = { label, intensity, note ->
                scope.launch {
                    dao.updateContent(editTarget.id, label, intensity, note, System.currentTimeMillis())
                }
                editing = null
            },
            onDelete = {
                scope.launch { dao.delete(editTarget.id) }
                editing = null
            },
        )
    }

    if (creating) {
        EditDiaryDialog(
            entry = null,
            onDismiss = { creating = false },
            onSave = { label, intensity, note ->
                val now = System.currentTimeMillis()
                scope.launch {
                    dao.upsert(
                        EmotionDiaryEntity(
                            diaryDate = LocalDate.now().toString(),
                            entryType = "manual",
                            moodLabel = label,
                            moodIntensity = intensity,
                            note = note,
                            autoKey = null,
                            createdAt = now,
                            updatedAt = now,
                            userEdited = true,
                        )
                    )
                }
                creating = false
            },
            onDelete = null,
        )
    }
}

@Composable
private fun DiaryCard(entry: EmotionDiaryEntity, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = entry.diaryDate,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary,
            )
            Text(
                text = if (entry.entryType == "auto") "  自动" else "  手动",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline,
            )
            Text(
                text = "  " + "●".repeat(entry.moodIntensity) + "○".repeat(5 - entry.moodIntensity),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Text(
            text = entry.moodLabel,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        if (entry.note.isNotBlank()) {
            Text(
                text = entry.note,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        HorizontalDivider(
            modifier = Modifier.padding(top = 10.dp),
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f),
        )
    }
}

@Composable
private fun EditDiaryDialog(
    entry: EmotionDiaryEntity?,
    onDismiss: () -> Unit,
    onSave: (String, Int, String) -> Unit,
    onDelete: (() -> Unit)?,
) {
    var label by remember { mutableStateOf(entry?.moodLabel ?: "") }
    var note by remember { mutableStateOf(entry?.note ?: "") }
    var intensity by remember { mutableIntStateOf(entry?.moodIntensity ?: 3) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (entry == null) "写一篇日记" else "编辑日记") },
        text = {
            Column {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it.take(6) },
                    label = { Text("心情标签（2–6 字）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.padding(top = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("强度", style = MaterialTheme.typography.labelMedium)
                    (1..5).forEach { i ->
                        Text(
                            text = if (i <= intensity) "●" else "○",
                            modifier = Modifier
                                .padding(horizontal = 6.dp)
                                .clickable { intensity = i },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("备注") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    maxLines = 4,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(label.trim(), intensity, note.trim()) },
                enabled = label.isNotBlank(),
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
