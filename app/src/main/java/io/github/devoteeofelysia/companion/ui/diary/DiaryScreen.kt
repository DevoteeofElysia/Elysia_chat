package io.github.devoteeofelysia.companion.ui.diary

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.devoteeofelysia.companion.CompanionApp
import io.github.devoteeofelysia.companion.data.db.EmotionDiaryEntity
import io.github.devoteeofelysia.companion.ui.theme.ElysiaBackdrop
import io.github.devoteeofelysia.companion.ui.theme.ElysiaGlassCard
import io.github.devoteeofelysia.companion.ui.theme.ElysiaGradientPillButton
import io.github.devoteeofelysia.companion.ui.theme.ElysiaIconChip
import io.github.devoteeofelysia.companion.ui.theme.ElysiaIcons
import io.github.devoteeofelysia.companion.ui.theme.ElysiaPillBadge
import io.github.devoteeofelysia.companion.ui.theme.ElysiaTopBar
import io.github.devoteeofelysia.companion.ui.theme.LocalElysiaPalette
import java.time.LocalDate
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiaryScreen(onBack: () -> Unit) {
    BackHandler { onBack() }
    var creating by remember { mutableStateOf(false) }

    ElysiaBackdrop {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                ElysiaTopBar(
                    title = "花笺日记",
                    subtitle = "每日 22:30 悄悄整理",
                    leading = {
                        ElysiaIconChip(onClick = onBack) { tint ->
                            ElysiaIcons.Back(tint)
                        }
                    },
                    trailing = {
                        ElysiaGradientPillButton(
                            text = "写一篇",
                            onClick = { creating = true },
                            horizontalPadding = 12.dp,
                            verticalPadding = 6.dp,
                        )
                    },
                )
            },
        ) { inner ->
            DiaryTabContent(
                creating = creating,
                onDismissCreate = { creating = false },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(inner),
            )
        }
    }
}

@Composable
fun DiaryTabContent(
    creating: Boolean,
    onDismissCreate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val app = context.applicationContext as CompanionApp
    val dao = app.container.db.emotionDiaryDao()
    val scope = rememberCoroutineScope()
    val palette = LocalElysiaPalette.current

    val entries by remember { dao.observeAll() }
        .collectAsStateWithLifecycle(initialValue = emptyList())

    var query by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<EmotionDiaryEntity?>(null) }

    val filtered = remember(entries, query) {
        if (query.isBlank()) entries
        else entries.filter {
            it.note.contains(query, ignoreCase = true) || it.moodLabel.contains(query, ignoreCase = true)
        }
    }

    Column(modifier = modifier) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            shape = RoundedCornerShape(20.dp),
            color = palette.capsuleBg,
            border = BorderStroke(1.dp, palette.capsuleBorder),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ElysiaIcons.Search(tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(
                            text = "搜索心情标签或花笺内容…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                ElysiaGlassCard {
                    Text(
                        text = if (query.isBlank()) {
                            "还没有日记。每天有窗口摘要后会自动生成一条；也可以点右上角「写一篇」亲自记录。"
                        } else {
                            "没搜到匹配的日记。"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(filtered, key = { it.id }) { entry ->
                    DiaryCard(entry = entry, onClick = { editing = entry })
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
            onDismiss = onDismissCreate,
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
                onDismissCreate()
            },
            onDelete = null,
        )
    }
}

@Composable
private fun DiaryCard(entry: EmotionDiaryEntity, onClick: () -> Unit) {
    val palette = LocalElysiaPalette.current
    val isAuto = entry.entryType == "auto"
    val parts = entry.diaryDate.split("-")
    val monthDay = if (parts.size >= 3) "${parts[1]}/${parts[2]}" else entry.diaryDate
    val yearLabel = if (parts.size >= 3) parts[0] else ""
    val ribbonColor = when {
        entry.moodIntensity >= 5 -> Color(0xFFE85B96)
        entry.moodIntensity >= 4 -> Color(0xFFA974E8)
        entry.moodIntensity >= 3 -> Color(0xFFE691B8)
        else -> Color(0xFF6DA6D8)
    }
    val paperBg = if (palette.isDark) Color(0xFF231936) else Color(0xFFFFFCF9)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = paperBg,
        border = BorderStroke(1.dp, ribbonColor.copy(alpha = if (palette.isDark) 0.38f else 0.26f)),
        shadowElevation = if (palette.isDark) 0.dp else 2.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            // 左侧邮戳式日期徽章
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = ribbonColor.copy(alpha = if (palette.isDark) 0.22f else 0.13f),
                border = BorderStroke(1.dp, ribbonColor.copy(alpha = 0.42f)),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = monthDay,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (palette.isDark) Color(0xFFFFD8EC) else ribbonColor,
                    )
                    if (yearLabel.isNotBlank()) {
                        Text(
                            text = yearLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "✦".repeat(entry.moodIntensity.coerceIn(1, 5)),
                        style = MaterialTheme.typography.labelSmall,
                        color = ribbonColor,
                    )
                }
            }

            // 右侧花笺手账内容区
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = entry.moodLabel,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    ElysiaPillBadge(
                        text = if (isAuto) "✿ 爱莉摘录" else "✎ 亲手写下",
                        containerColor = if (isAuto) palette.pillPinkBg else palette.pillTealBg,
                        contentColor = if (isAuto) palette.pillPinkFg else palette.pillTealFg,
                    )
                }
                if (entry.note.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = entry.note,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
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
        title = { Text(if (entry == null) "写一篇花笺日记" else "编辑日记") },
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
                            text = if (i <= intensity) "✦" else "✧",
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
