package io.github.devoteeofelysia.companion.ui.persona

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.devoteeofelysia.companion.persona.ElysiaLoreBook
import io.github.devoteeofelysia.companion.persona.LoreCategory
import io.github.devoteeofelysia.companion.persona.LoreEntry
import io.github.devoteeofelysia.companion.ui.theme.ElysiaAvatar
import io.github.devoteeofelysia.companion.ui.theme.ElysiaBackdrop
import io.github.devoteeofelysia.companion.ui.theme.ElysiaIconChip
import io.github.devoteeofelysia.companion.ui.theme.ElysiaIcons
import io.github.devoteeofelysia.companion.ui.theme.ElysiaPillBadge
import io.github.devoteeofelysia.companion.ui.theme.ElysiaTopBar
import io.github.devoteeofelysia.companion.ui.theme.LocalElysiaPalette

/**
 * 「乐土典藏」—— 内置爱莉希雅结构化设定数据库浏览器（v1.8.0）：
 * 直观展示已注入对话防漂移引擎的身份来历、十三英桀羁绊、性格处世、说话习惯与经典语录。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LoreBookScreen(onBack: () -> Unit) {
    BackHandler { onBack() }
    val palette = LocalElysiaPalette.current

    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<LoreCategory?>(null) }

    val filtered = remember(query, selectedCategory) {
        val q = query.trim()
        ElysiaLoreBook.ALL_ENTRIES.filter { entry ->
            val catOk = selectedCategory == null || entry.category == selectedCategory
            val qOk = q.isEmpty() ||
                entry.title.contains(q, true) ||
                entry.summary.contains(q, true) ||
                entry.keywords.any { it.contains(q, true) }
            catOk && qOk
        }
    }

    ElysiaBackdrop {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                ElysiaTopBar(
                    title = "乐土典藏",
                    subtitle = "爱莉希雅设定库 · ${ElysiaLoreBook.ALL_ENTRIES.size} 条已接入对话",
                    leading = {
                        ElysiaIconChip(onClick = onBack) { tint -> ElysiaIcons.Back(tint) }
                    },
                )
            },
        ) { inner ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(inner),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(11.dp),
            ) {
                // 顶部深邃水晶名片
                item(key = "lore_hero") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(0xFF23163B), Color(0xFF4A2463), Color(0xFF833A74))
                                )
                            )
                            .padding(16.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            ElysiaAvatar(size = 52.dp, ringWidth = 2.dp)
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = "✦ 真我 · 始源与人之律者",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFFFB8DE),
                                    fontWeight = FontWeight.Bold,
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = "往世乐土角色设定数据库",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFFFFF6FB),
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "每次对话自动按话题检索相关条目，并结合近程人设锚点防止长对话遗忘♪",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFE7C7E9),
                                )
                            }
                        }
                    }
                }

                // 搜索框
                item(key = "lore_search") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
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
                                        text = "搜索英桀名字、称号、台词或性格设定…",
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
                }

                // 分类筛选横排
                item(key = "lore_cats") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CategoryFilterChip(
                            label = "全部 (${ElysiaLoreBook.ALL_ENTRIES.size})",
                            selected = selectedCategory == null,
                            onClick = { selectedCategory = null },
                        )
                        LoreCategory.entries.forEach { cat ->
                            val count = ElysiaLoreBook.ALL_ENTRIES.count { it.category == cat }
                            CategoryFilterChip(
                                label = "${cat.title} ($count)",
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                            )
                        }
                    }
                }

                items(filtered, key = { it.id }) { entry ->
                    LoreEntryCard(entry = entry)
                }

                item { Spacer(Modifier.height(10.dp)) }
            }
        }
    }
}

@Composable
private fun CategoryFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalElysiaPalette.current
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(999.dp),
        color = if (selected) Color(0xFFEB72A8) else palette.capsuleBg,
        border = BorderStroke(1.dp, if (selected) Color(0xFFEB72A8) else palette.capsuleBorder),
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LoreEntryCard(entry: LoreEntry) {
    val palette = LocalElysiaPalette.current
    val accent = when (entry.category) {
        LoreCategory.IDENTITY -> Color(0xFFEA66A2)
        LoreCategory.RELATIONSHIP -> Color(0xFFA070E6)
        LoreCategory.PERSONALITY -> Color(0xFF5FA2DE)
        LoreCategory.SPEECH_HABIT -> Color(0xFF45AD97)
        LoreCategory.QUOTES -> Color(0xFFE08C58)
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = palette.cardBg,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                ElysiaPillBadge(
                    text = entry.category.badge,
                    containerColor = accent.copy(alpha = if (palette.isDark) 0.24f else 0.14f),
                    contentColor = if (palette.isDark) Color(0xFFFFE5F2) else accent,
                )
            }
            Text(
                text = entry.summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 19.sp,
            )
            if (entry.keywords.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    entry.keywords.take(6).forEach { kw ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = palette.capsuleBg,
                        ) {
                            Text(
                                text = "#$kw",
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.outline,
                            )
                        }
                    }
                }
            }
        }
    }
}
